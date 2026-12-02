package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class DomParsingUtils {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("([0-9][0-9,]*\\.?[0-9]*)");
    private static final Pattern VARIANT_TOKEN_PATTERN =
            Pattern.compile("\\b(\\d+\\s?(?:GB|TB|MB)|XS|S|M|L|XL|XXL|Black|White|Blue|Olive|Obsidian|Cream|Red|Green)\\b", Pattern.CASE_INSENSITIVE);

    private DomParsingUtils() {}

    public static Optional<String> firstText(Document doc, String... cssSelectors) {
        for (String selector : cssSelectors) {
            Element el = doc.selectFirst(selector);
            if (el != null && !el.text().isBlank()) {
                return Optional.of(el.text().trim());
            }
        }
        return Optional.empty();
    }

    public static BigDecimal parsePrice(String rawText, String contextLabel) {
        if (rawText == null || rawText.isBlank()) {
            throw new DomExtractionException("Missing price text for: " + contextLabel);
        }
        Matcher matcher = NUMBER_PATTERN.matcher(rawText);
        if (!matcher.find()) {
            throw new DomExtractionException("Could not parse numeric price from '" + rawText + "' (" + contextLabel + ")");
        }
        String sanitized = matcher.group(1).replace(",", "");
        return new BigDecimal(sanitized).setScale(2, RoundingMode.HALF_UP);
    }

    public static Optional<BigDecimal> parseOptionalPrice(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return Optional.empty();
        }
        Matcher matcher = NUMBER_PATTERN.matcher(rawText);
        if (!matcher.find()) {
            return Optional.empty();
        }
        String sanitized = matcher.group(1).replace(",", "");
        return Optional.of(new BigDecimal(sanitized).setScale(2, RoundingMode.HALF_UP));
    }

    public static Optional<String> findProductJsonLd(Document doc) {
        for (Element script : doc.select("script[type=application/ld+json]")) {
            String json = script.data();
            if (json.contains("\"@type\"") && json.contains("Product")) {
                return Optional.of(json);
            }
        }
        return Optional.empty();
    }

    public static Optional<String> extractJsonField(String json, String key) {
        Pattern pattern = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*(?:\"([^\"]+)\"|([0-9]+(?:\\.[0-9]+)?))"
        );
        Matcher matcher = pattern.matcher(json);
        if (matcher.find()) {
            return Optional.ofNullable(matcher.group(1) != null ? matcher.group(1).trim() : matcher.group(2).trim());
        }
        return Optional.empty();
    }

    public static String extractVariantAttributes(String title) {
        if (title == null || title.isBlank()) {
            return "";
        }
        Matcher matcher = VARIANT_TOKEN_PATTERN.matcher(title);
        List<String> tokens = new ArrayList<>();
        while (matcher.find()) {
            String normalized = matcher.group(1).replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
            if (!tokens.contains(normalized)) {
                tokens.add(normalized);
            }
        }
        return String.join("_", tokens);
    }
}