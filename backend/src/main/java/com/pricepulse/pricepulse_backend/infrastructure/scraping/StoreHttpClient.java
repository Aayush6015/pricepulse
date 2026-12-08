package com.pricepulse.pricepulse_backend.infrastructure.scraping;

import com.pricepulse.pricepulse_backend.domain.exception.ScrapingException;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PushbackInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.GZIPInputStream;

@Component
public class StoreHttpClient {

    private static final Logger log = LoggerFactory.getLogger(StoreHttpClient.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(15);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);
    private static final long MIN_STORE_GAP_MS = 2_500L;
    private static final long MAX_JITTER_MS = 1_500L;
    private static final Pattern SOULED_STORE_SLUG_PATTERN = Pattern.compile("/product/([^/?#]+)");

    private static final Set<StoreType> BROWSER_FIRST_STORES = Set.of(StoreType.AJIO, StoreType.MYNTRA);

    private static final List<String> USER_AGENTS = List.of(
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0",
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    );

    private final HttpClient httpClient;
    private final PlaywrightHtmlFetcher playwrightHtmlFetcher;
    private final Map<StoreType, Instant> lastRequestByStore = new ConcurrentHashMap<>();
    private final boolean enforcePolitenessDelay;

    @Autowired
    public StoreHttpClient(PlaywrightHtmlFetcher playwrightHtmlFetcher) {
        this(
                HttpClient.newBuilder()
                        .version(HttpClient.Version.HTTP_1_1)
                        .followRedirects(HttpClient.Redirect.NORMAL)
                        .connectTimeout(CONNECT_TIMEOUT)
                        .build(),
                playwrightHtmlFetcher,
                true
        );
    }

    StoreHttpClient(HttpClient httpClient, boolean enforcePolitenessDelay) {
        this(httpClient, null, enforcePolitenessDelay);
    }

    StoreHttpClient(HttpClient httpClient, PlaywrightHtmlFetcher playwrightHtmlFetcher, boolean enforcePolitenessDelay) {
        this.httpClient = httpClient;
        this.playwrightHtmlFetcher = playwrightHtmlFetcher;
        this.enforcePolitenessDelay = enforcePolitenessDelay;
    }

    public String fetchHtml(StoreType storeType, String canonicalUrl) {
        if (enforcePolitenessDelay) {
            applyPolitenessDelay(storeType);
        }

        if (storeType == StoreType.SOULED_STORE) {
            return fetchSouledStorePayload(canonicalUrl);
        }

        if (BROWSER_FIRST_STORES.contains(storeType)
                && playwrightHtmlFetcher != null
                && playwrightHtmlFetcher.isEnabled()) {
            log.info("Routing {} directly through Playwright browser session", storeType);
            String renderedHtml = playwrightHtmlFetcher.fetchRenderedHtml(storeType, canonicalUrl);
            validateNotBotWall(storeType, renderedHtml);
            return renderedHtml;
        }

        try {
            return fetchViaHttpClient(storeType, canonicalUrl);
        } catch (ScrapingException ex) {
            boolean canFallback = (ex.getStatusCode() == 403 || ex.getStatusCode() == 503)
                    && playwrightHtmlFetcher != null
                    && playwrightHtmlFetcher.isEnabled();
            if (canFallback) {
                log.info("HttpClient blocked by {} (HTTP {}), retrying with Playwright fallback",
                        storeType, ex.getStatusCode());
                String renderedHtml = playwrightHtmlFetcher.fetchRenderedHtml(storeType, canonicalUrl);
                validateNotBotWall(storeType, renderedHtml);
                return renderedHtml;
            }
            throw ex;
        }
    }

    private String fetchSouledStorePayload(String canonicalUrl) {
        String slug = extractSouledStoreSlug(canonicalUrl);
        if (slug.isEmpty()) {
            return fetchViaHttpClient(StoreType.SOULED_STORE, canonicalUrl);
        }

        String pageHtml;
        try {
            pageHtml = fetchViaHttpClient(StoreType.SOULED_STORE, canonicalUrl);
        } catch (ScrapingException ex) {
            log.debug("Souled Store HTML shell unavailable for {}, using slug metadata fallback: {}", slug, ex.getMessage());
            pageHtml = "<html><head><title>" + slug + "</title></head><body></body></html>";
        }

        String pricingUrl = "https://api.thesouledstore.com/api/v2/product/" + slug + "/pricing";
        String inventoryUrl = "https://api.thesouledstore.com/api/v2/product/" + slug + "/inventory";

        String pricingJson = fetchJson(StoreType.SOULED_STORE, pricingUrl, canonicalUrl);
        String inventoryJson = "{}";
        try {
            inventoryJson = fetchJson(StoreType.SOULED_STORE, inventoryUrl, canonicalUrl);
        } catch (ScrapingException ex) {
            log.warn("Souled Store inventory fetch failed for {}: {}", slug, ex.getMessage());
        }

        String safePricing = pricingJson.replace("</", "<\\/");
        String safeInventory = inventoryJson.replace("</", "<\\/");

        return pageHtml
                + "\n<script id=\"__PRICEPULSE_SOULED_STORE_PRICING__\" type=\"application/json\">"
                + safePricing
                + "</script>"
                + "\n<script id=\"__PRICEPULSE_SOULED_STORE_INVENTORY__\" type=\"application/json\">"
                + safeInventory
                + "</script>";
    }

    private String extractSouledStoreSlug(String canonicalUrl) {
        Matcher matcher = SOULED_STORE_SLUG_PATTERN.matcher(URI.create(canonicalUrl).getPath());
        return matcher.find() ? matcher.group(1).trim() : "";
    }

    private String fetchJson(StoreType storeType, String apiUrl, String refererUrl) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", pickUserAgent())
                .header("Accept", "application/json, text/plain, */*")
                .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Accept-Encoding", "gzip")
                .header("Origin", "https://www.thesouledstore.com")
                .header("Referer", refererUrl)
                .GET()
                .build();

        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            int status = response.statusCode();

            if (status == 429 || status == 403 || status == 503) {
                throw new ScrapingException("Blocked or rate-limited by " + storeType + " API (HTTP " + status + ")", status);
            }
            if (status < 200 || status >= 300) {
                throw new ScrapingException("Unexpected HTTP status " + status + " from " + storeType + " API", status);
            }

            return decodeBody(response);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScrapingException("API fetch interrupted for " + apiUrl, e);
        } catch (IOException e) {
            throw new ScrapingException("Network I/O error fetching " + apiUrl + ": " + e.getMessage(), e);
        }
    }

    private String fetchViaHttpClient(StoreType storeType, String canonicalUrl) {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(canonicalUrl))
                .timeout(REQUEST_TIMEOUT)
                .header("User-Agent", pickUserAgent())
                .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8")
                .header("Accept-Language", "en-IN,en-GB;q=0.9,en-US;q=0.8,en;q=0.7")
                .header("Accept-Encoding", "gzip")
                .header("Cache-Control", "no-cache")
                .header("Sec-Fetch-Dest", "document")
                .header("Sec-Fetch-Mode", "navigate")
                .header("Sec-Fetch-Site", "none")
                .header("Upgrade-Insecure-Requests", "1")
                .GET()
                .build();

        try {
            HttpResponse<byte[]> response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
            int status = response.statusCode();

            if (status == 429 || status == 403 || status == 503) {
                throw new ScrapingException("Blocked or rate-limited by " + storeType + " (HTTP " + status + ")", status);
            }
            if (status < 200 || status >= 300) {
                throw new ScrapingException("Unexpected HTTP status " + status + " from " + storeType, status);
            }

            String html = decodeBody(response);
            validateNotBotWall(storeType, html);
            return html;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScrapingException("HTTP fetch interrupted for " + canonicalUrl, e);
        } catch (IOException e) {
            throw new ScrapingException("Network I/O error fetching " + canonicalUrl + ": " + e.getMessage(), e);
        }
    }

    private void applyPolitenessDelay(StoreType storeType) {
        Instant now = Instant.now();
        Instant previous = lastRequestByStore.put(storeType, now);
        if (previous == null) {
            return;
        }

        long elapsedMs = Duration.between(previous, now).toMillis();
        long targetDelayMs = MIN_STORE_GAP_MS + ThreadLocalRandom.current().nextLong(MAX_JITTER_MS);
        long remainingMs = targetDelayMs - elapsedMs;

        if (remainingMs > 0) {
            try {
                Thread.sleep(remainingMs);
                lastRequestByStore.put(storeType, Instant.now());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ScrapingException("Politeness sleep interrupted for " + storeType, e);
            }
        }
    }

    private String decodeBody(HttpResponse<byte[]> response) throws IOException {
        byte[] rawBytes = response.body();
        if (rawBytes == null || rawBytes.length == 0) {
            return "";
        }

        String encoding = response.headers()
                .firstValue("Content-Encoding")
                .orElse("")
                .toLowerCase(Locale.ROOT);

        if (encoding.contains("gzip")) {
            try (PushbackInputStream pushback = new PushbackInputStream(new ByteArrayInputStream(rawBytes), 2)) {
                byte[] header = new byte[2];
                int read = pushback.read(header);
                if (read > 0) {
                    pushback.unread(header, 0, read);
                }
                boolean isActuallyGzip = read == 2 && (header[0] == (byte) 0x1F) && (header[1] == (byte) 0x8B);
                try (InputStream stream = isActuallyGzip ? new GZIPInputStream(pushback) : pushback) {
                    return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }

        return new String(rawBytes, StandardCharsets.UTF_8);
    }

    private void validateNotBotWall(StoreType storeType, String html) {
        String lower = html.toLowerCase(Locale.ROOT);
        boolean isAmazonCaptcha = lower.contains("enter the characters you see below")
                || lower.contains("api-services-support@amazon.com");
        boolean isWafBlock = lower.contains("cf-browser-verification")
                || lower.contains("<title>access denied</title>")
                || lower.contains("are you a human?");
        boolean isStandaloneCaptcha = lower.contains("<title>captcha</title>")
                || (lower.contains("g-recaptcha") && html.length() < 25_000);

        if (isAmazonCaptcha || isWafBlock || isStandaloneCaptcha) {
            throw new ScrapingException("Bot challenge / CAPTCHA page returned by " + storeType, 403);
        }
    }

    private String pickUserAgent() {
        int index = ThreadLocalRandom.current().nextInt(USER_AGENTS.size());
        return USER_AGENTS.get(index);
    }
}