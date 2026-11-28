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

    private final AjioNormalizer ajioNormalizer;

    private static final Set<String> ALLOWED_SHORTENER_HOSTS = Set.of(
            "amzn.in", "amzn.to", "dl.flipkart.com", "fkrt.it", "myntr.it", "myntra.com", "ajio.me");

    private static final int MAX_REDIRECT_HOPS = 3;
    private final HttpClient httpClient;

    public HttpRedirectResolver(AjioNormalizer ajioNormalizer) {
        this.httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.ajioNormalizer = ajioNormalizer;
    }

    @Override
    public String resolve(String rawUrl) {
        String currentUrl = rawUrl;
        for (int hop = 0; hop < MAX_REDIRECT_HOPS; hop++) {
            URI uri = parseUri(currentUrl);
            String host = extractNormalizedHost(uri);

            if (!ALLOWED_SHORTENER_HOSTS.contains(host)) {
                return currentUrl;
            }

            currentUrl = fetchNextLocationHeader(uri);
        }
        throw new UrlNormalizationException("Too many redirects while expanding short URL: " + rawUrl);
    }

    private String fetchNextLocationHeader(URI uri) {
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .method("HEAD", HttpRequest.BodyPublishers.noBody())
                    .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                    .timeout(Duration.ofSeconds(5))
                    .build();

            HttpResponse<Void> response = httpClient.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() == 405) {
                HttpRequest gRequest = HttpRequest.newBuilder(uri)
                        .GET()
                        .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                        .timeout(Duration.ofSeconds(5))
                        .build();
                response = httpClient.send(gRequest, HttpResponse.BodyHandlers.discarding());
            }

            return response.headers()
                    .firstValue("Location")
                    .map(location -> uri.resolve(location).toString())
                    .orElseThrow(() -> new UrlNormalizationException(
                            "Shortener URL did not return a Location header: " + uri));
        } catch (IOException e) {
            throw new UrlNormalizationException("Network error expanding short URL: " + uri, e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UrlNormalizationException("Interrupted while expanding short URL: " + uri, e);
        }
    }

    static URI parseUri(String url) {
        try {
            URI uri = URI.create(url.trim());
            if (uri.getScheme() == null
                    || (!uri.getScheme().equalsIgnoreCase("http") && !uri.getScheme().equalsIgnoreCase("https"))) {
                throw new UrlNormalizationException("URL must start with http:// or https://");
            }
            if (uri.getHost() == null || uri.getHost().isBlank()) {
                throw new UrlNormalizationException("URL is missing a valid host: " + url);
            }
            return uri;
        } catch (IllegalArgumentException e) {
            throw new UrlNormalizationException("Malformed URL syntax: " + url, e);
        }

    }

    static String extractNormalizedHost(URI uri) {
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return host.startsWith("www.") ? host.substring(4) : host;
    }
}
