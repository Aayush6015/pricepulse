package com.pricepulse.pricepulse_backend.infrastructure.scraping;

import com.microsoft.playwright.*;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.WaitUntilState;
import com.pricepulse.pricepulse_backend.domain.exception.ScrapingException;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;

@Component
public class PlaywrightHtmlFetcher {

    private static final Logger log = LoggerFactory.getLogger(PlaywrightHtmlFetcher.class);
    private static final Set<StoreType> WARMUP_REQUIRED_STORES = Set.of(StoreType.AJIO, StoreType.MYNTRA);

    private final boolean enabled;
    private final boolean headless;
    private final Path profileDir;

    public PlaywrightHtmlFetcher(
            @Value("${pricepulse.scraping.playwright-enabled:true}") boolean enabled,
            @Value("${pricepulse.scraping.playwright-headless:true}") boolean headless) {
        this.enabled = enabled;
        this.headless = headless;
        this.profileDir = Paths.get(System.getProperty("java.io.tmpdir"), "pricepulse-chrome-profile");
    }

    public boolean isEnabled() {
        return enabled;
    }

    public synchronized String fetchRenderedHtml(StoreType storeType, String canonicalUrl) {
        if (!enabled) {
            throw new ScrapingException("Playwright browser fallback is disabled for " + storeType, 403);
        }

        log.info("Launching Chrome persistent context (headless={}) for {} -> {}", headless, storeType, canonicalUrl);

        try {
            Files.createDirectories(profileDir);
        } catch (Exception e) {
            throw new ScrapingException("Failed to initialize browser profile directory: " + e.getMessage(), e);
        }

        try (Playwright playwright = Playwright.create();
             BrowserContext context = launchPersistentContext(playwright)) {

            context.addInitScript("""
                    Object.defineProperty(navigator, 'webdriver', { get: () => undefined });
                    window.chrome = window.chrome || { runtime: {} };
                    """);

            Page page = context.pages().isEmpty() ? context.newPage() : context.pages().get(0);
            URI uri = URI.create(canonicalUrl);
            String origin = uri.getScheme() + "://" + uri.getHost() + "/";

            if (WARMUP_REQUIRED_STORES.contains(storeType)) {
                warmUpStoreSessionIfNeeded(context, page, storeType, origin);
            }

            Page.NavigateOptions navOptions = new Page.NavigateOptions()
                    .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                    .setTimeout(30_000);
            if (WARMUP_REQUIRED_STORES.contains(storeType)) {
                navOptions.setReferer(origin);
            }

            Response response = page.navigate(canonicalUrl, navOptions);

            int status = response != null ? response.status() : 200;
            if (status == 403 || status == 429 || status == 503) {
                resetProfileDir();
                throw new ScrapingException("Browser blocked by " + storeType + " (HTTP " + status + ")", status);
            }

            if (storeType == StoreType.SOULED_STORE) {
                try {
                    page.waitForSelector(
                            "#pdp_product_info [class*='Price'], #pdp_product_info [class*='price'], [class*='nonmembershipProductPrice'], [class*='splProductPrice']",
                            new Page.WaitForSelectorOptions().setTimeout(15_000)
                    );
                } catch (PlaywrightException e) {
                    log.warn("Timed out waiting for Souled Store price hydration on {}: {}", canonicalUrl, e.getMessage());
                }
            }

            try {
                page.waitForLoadState(LoadState.NETWORKIDLE, new Page.WaitForLoadStateOptions().setTimeout(10_000));
            } catch (PlaywrightException ignored) {
            }
            page.waitForTimeout(1_500);

            String html = page.content();
            if (html == null || html.isBlank()) {
                throw new ScrapingException("Empty DOM returned by browser for " + storeType);
            }
            return html;
        } catch (ScrapingException ex) {
            if (ex.getStatusCode() == 403) {
                resetProfileDir();
            }
            throw ex;
        } catch (PlaywrightException ex) {
            throw new ScrapingException("Playwright render failed for " + storeType + ": " + ex.getMessage(), ex);
        }
    }

    private BrowserContext launchPersistentContext(Playwright playwright) {
        List<String> args = headless
                ? List.of("--headless=new", "--disable-blink-features=AutomationControlled", "--no-sandbox", "--disable-dev-shm-usage")
                : List.of("--disable-blink-features=AutomationControlled", "--no-sandbox", "--disable-dev-shm-usage");

        try {
            return playwright.chromium().launchPersistentContext(
                    profileDir,
                    baseContextOptions(args).setChannel("chrome")
            );
        } catch (PlaywrightException chromeUnavailable) {
            log.debug("System Chrome channel unavailable, falling back to bundled Chromium: {}",
                    chromeUnavailable.getMessage());
            return playwright.chromium().launchPersistentContext(
                    profileDir,
                    baseContextOptions(args)
                            .setUserAgent("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36")
            );
        }
    }

    private BrowserType.LaunchPersistentContextOptions baseContextOptions(List<String> args) {
        return new BrowserType.LaunchPersistentContextOptions()
                .setHeadless(headless)
                .setIgnoreDefaultArgs(List.of("--enable-automation"))
                .setArgs(args)
                .setLocale("en-IN")
                .setTimezoneId("Asia/Kolkata")
                .setViewportSize(1366, 768);
    }

    private void warmUpStoreSessionIfNeeded(BrowserContext context, Page page, StoreType storeType, String origin) {
        if (hasValidatedAkamaiCookie(context, origin)) {
            return;
        }

        log.info("Warming up {} origin session to validate Akamai sensor cookie", storeType);
        Response homeResponse = page.navigate(origin, new Page.NavigateOptions()
                .setWaitUntil(WaitUntilState.DOMCONTENTLOADED)
                .setTimeout(25_000));

        if (homeResponse != null && (homeResponse.status() == 403 || homeResponse.status() == 503)) {
            throw new ScrapingException("Origin warmup blocked by " + storeType + " (HTTP " + homeResponse.status() + ")", homeResponse.status());
        }

        for (int attempt = 0; attempt < 4; attempt++) {
            double x = 220 + ThreadLocalRandom.current().nextInt(500);
            double y = 180 + ThreadLocalRandom.current().nextInt(350);
            page.mouse().move(x, y);
            page.mouse().wheel(0, 180 + ThreadLocalRandom.current().nextInt(220));
            page.waitForTimeout(1_200);

            if (hasValidatedAkamaiCookie(context, origin)) {
                log.info("Validated Akamai _abck session cookie for {}", storeType);
                return;
            }
        }
    }

    private boolean hasValidatedAkamaiCookie(BrowserContext context, String origin) {
        return context.cookies(origin).stream()
                .anyMatch(c -> "_abck".equals(c.name) && c.value != null && !c.value.contains("~-1~"));
    }

    private void resetProfileDir() {
        if (!Files.exists(profileDir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(profileDir)) {
            walk.sorted(Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.deleteIfExists(path);
                        } catch (IOException ignored) {
                        }
                    });
        } catch (IOException ignored) {
        }
    }
}