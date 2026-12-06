package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Locale;
import java.util.Set;

@Component
public class HttpRedirectResolver implements RedirectResolver {

    private static final Set<String> SHORTENER_HOSTS = Set.of(
            "amzn.in",
            "amzn.to",
            "fkrt.it",
            "dl.flipkart.com",
            "myntr.it",
            "ajiio.in",
            "ajio.me",
            "bit.ly",
            "tinyurl.com"
    );

    private final HttpClient httpClient;

    public HttpRedirectResolver() {
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @Override
    public String resolve(String rawUrl) {
        URI uri = parseUri(rawUrl);
        String host = extractNormalizedHost(uri);

        if (!SHORTENER_HOSTS.contains(host)) {
            return rawUrl;
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(10))
                .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .method("HEAD", HttpRequest.BodyPublishers.noBody())
                .build();

        try {
            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return response.headers()
                    .firstValue("Location")
                    .map(location -> uri.resolve(location).toString())
                    .orElseThrow(() -> new UrlNormalizationException("Shortener URL did not return a Location header: " + rawUrl));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UrlNormalizationException("Interrupted while expanding shortener URL: " + rawUrl);
        } catch (IOException e) {
            throw new UrlNormalizationException("Failed to expand shortener URL: " + rawUrl);
        }
    }

    public static URI parseUri(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
                throw new UrlNormalizationException("Only HTTP and HTTPS URLs are supported: " + rawUrl);
            }
            return uri;
        } catch (IllegalArgumentException ex) {
            throw new UrlNormalizationException("Malformed product URL: " + rawUrl);
        }
    }

    public static String extractNormalizedHost(URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new UrlNormalizationException("URL is missing a valid host: " + uri);
        }
        String lower = host.toLowerCase(Locale.ROOT);
        return lower.startsWith("www.") ? lower.substring(4) : lower;
    }
}