package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class MyntraDomExtractor implements DomExtractorStrategy {

    private static final Pattern BRAND_PREFIX_PATTERN = Pattern
            .compile("^(.+?)\\s+(?:Men|Women|Boys|Girls|Unisex|Kids)\\b");

    @Override
    public StoreType supportedStore() {
        return StoreType.MYNTRA;
    }

    @Override
    public ScrapedProductData extract(Document document) {
        if (document == null) {
            throw new DomExtractionException("MYNTRA response document is null");
        }

        // 1. Hydrated DOM selectors (when rendered via browser)
        String domBrand = firstNonBlankElementText(document, "h1.pdp-title", ".pdp-title");
        String domTitle = firstNonBlankElementText(document, "h1.pdp-name", ".pdp-name");

        // 2. JSON-LD <script type="application/ld+json"> block
        String ldBlock = extractProductJsonLdBlock(document);
        String ldTitle = extractRegexGroup(ldBlock, "\"name\"\\s*:\\s*\"([^\"]+)\"");
        String ldBrand = firstNonBlank(
                extractRegexGroup(ldBlock, "\"brand\"\\s*:\\s*\\{[^}]*?\"name\"\\s*:\\s*\"([^\"]+)\""),
                extractRegexGroup(ldBlock, "\"brand\"\\s*:\\s*\"([^\"]+)\""));

        // 3. Embedded window.__myx JSON state and OpenGraph meta fallbacks
        String html = document.html();
        String myxBrand = firstNonBlank(
                extractRegexGroup(html, "\"brand\"\\s*:\\s*\\{[^}]*?\"name\"\\s*:\\s*\"([^\"]+)\""),
                extractRegexGroup(html, "\"brandName\"\\s*:\\s*\"([^\"]+)\""));
        String myxTitle = firstNonBlank(
                extractRegexGroup(html, "\"pdpData\"\\s*:\\s*\\{[\\s\\S]{0,1500}?\"name\"\\s*:\\s*\"([^\"]+)\""),
                extractRegexGroup(html, "\"name\"\\s*:\\s*\"([^\"]+)\"\\s*,\\s*\"subTitle\""),
                extractOgTitle(document));

        String brand = firstNonBlank(domBrand, ldBrand, myxBrand);
        String rawTitle = firstNonBlank(domTitle, ldTitle, myxTitle)
                .replaceFirst("(?i)^unknown\\s+", "")
                .trim();

        if (brand.isBlank()) {
            brand = inferBrand(document, rawTitle);
        }

        String fullTitle;
        if (!brand.isBlank()
                && !brand.equalsIgnoreCase("Unknown")
                && !rawTitle.toLowerCase(Locale.ROOT).startsWith(brand.toLowerCase(Locale.ROOT))) {
            fullTitle = brand + " " + rawTitle;
        } else {
            fullTitle = rawTitle;
        }

        BigDecimal price = extractPrice(document, ldBlock, html);
        if (fullTitle.isBlank() || price == null) {
            throw new DomExtractionException("Missing title or price in MYNTRA response");
        }

        boolean inStock = !ldBlock.toLowerCase(Locale.ROOT).contains("outofstock")
                && document.selectFirst(".size-buttons-out-of-stock-label") == null;
        String resolvedBrand = brand.isBlank() ? "Unknown" : brand;
        BigDecimal mrp = extractMrp(document, html, price);
        String category = firstNonBlank(
                extractRegexGroup(html, "\"articleType\"\\s*:\\s*\\{[^}]*?\"typeName\"\\s*:\\s*\"([^\"]+)\""),
                "Apparel");

        return new ScrapedProductData(
                fullTitle,
                price,
                mrp,
                inStock,
                resolvedBrand,
                category,
                DomParsingUtils.extractVariantAttributes(fullTitle));
    }

    private String extractProductJsonLdBlock(Document document) {
        for (Element script : document.select("script[type=application/ld+json]")) {
            String data = script.data();
            if (data.contains("\"@type\"") && data.contains("Product")) {
                return data;
            }
        }
        return "";
    }

    private String extractOgTitle(Document document) {
        Element ogMeta = document.selectFirst("meta[property=og:title], meta[name=og:title]");
        if (ogMeta == null) {
            return "";
        }
        return ogMeta.attr("content")
                .replaceFirst("(?i)^Buy\\s+", "")
                .replaceFirst("\\s+-\\s+[^|]+\\|\\s*Myntra.*$", "")
                .replaceFirst("\\s*\\|\\s*Myntra.*$", "")
                .trim();
    }

    private String inferBrand(Document document, String cleanTitle) {
        Matcher titleMatcher = BRAND_PREFIX_PATTERN.matcher(cleanTitle);
        if (titleMatcher.find()) {
            return titleMatcher.group(1).trim();
        }

        Element canonicalLink = document.selectFirst("link[rel=canonical]");
        String candidateUrl = canonicalLink != null ? canonicalLink.attr("href") : document.baseUri();
        if (candidateUrl != null && !candidateUrl.isBlank()) {
            try {
                String[] segments = URI.create(candidateUrl).getPath().split("/");
                if (segments.length >= 4 && !segments[2].equals("b") && !segments[1].equals("p")) {
                    return Arrays.stream(segments[2].replace('+', ' ').replace('-', ' ').trim().split("\\s+"))
                            .map(w -> (w.equalsIgnoreCase("of") || w.equalsIgnoreCase("and"))
                                    ? w.toLowerCase(Locale.ROOT)
                                    : Character.toUpperCase(w.charAt(0)) + w.substring(1).toLowerCase(Locale.ROOT))
                            .collect(Collectors.joining(" "));
                }
            } catch (Exception ignored) {
                // Fall back to Unknown if URL is relative or malformed
            }
        }
        return "Unknown";
    }

    private BigDecimal extractPrice(Document document, String ldBlock, String html) {
        String domPriceText = firstNonBlankElementText(document, ".pdp-price strong",
                ".pdp-discount-container .pdp-price");
        BigDecimal domPrice = parsePrice(domPriceText);
        if (domPrice != null) {
            return domPrice;
        }

        String ldPriceText = firstNonBlank(
                extractRegexGroup(ldBlock, "\"price\"\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)\"?"),
                extractRegexGroup(ldBlock, "\"lowPrice\"\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)\"?"));
        BigDecimal ldPrice = parsePrice(ldPriceText);
        if (ldPrice != null) {
            return ldPrice;
        }

        String myxPriceText = firstNonBlank(
                extractRegexGroup(html, "\"discountedPrice\"\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)\"?"),
                extractRegexGroup(html, "\"discounted\"\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)\"?"),
                extractRegexGroup(html, "\"price\"\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)\"?"));
        return parsePrice(myxPriceText);
    }

    private BigDecimal extractMrp(Document document, String html, BigDecimal currentPrice) {
        String domMrpText = firstNonBlankElementText(document, ".pdp-mrp s", ".pdp-mrp");
        BigDecimal domMrp = parsePrice(domMrpText);
        if (domMrp != null && domMrp.compareTo(currentPrice) >= 0) {
            return domMrp;
        }

        String myxMrpText = extractRegexGroup(html, "\"mrp\"\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)\"?");
        BigDecimal myxMrp = parsePrice(myxMrpText);
        if (myxMrp != null && myxMrp.compareTo(currentPrice) >= 0) {
            return myxMrp;
        }

        return currentPrice;
    }

    private BigDecimal parsePrice(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String digits = raw.replaceAll("[^0-9.]", "");
        if (digits.isEmpty()) {
            return null;
        }
        try {
            BigDecimal value = new BigDecimal(digits).setScale(2, RoundingMode.HALF_UP);
            return value.compareTo(BigDecimal.ZERO) > 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String firstNonBlankElementText(Document doc, String... selectors) {
        for (String selector : selectors) {
            Element el = doc.selectFirst(selector);
            if (el != null && !el.text().isBlank()) {
                return cleanBrand(el.text());
            }
        }
        return "";
    }

    private String cleanBrand(String value) {
        String trimmed = value == null ? "" : value.trim();
        return trimmed.equalsIgnoreCase("Unknown") ? "" : trimmed;
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            String cleaned = cleanBrand(v);
            if (!cleaned.isEmpty()) {
                return cleaned;
            }
        }
        return "";
    }

    private String extractRegexGroup(String text, String regex) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        Matcher matcher = Pattern.compile(regex).matcher(text);
        return matcher.find() ? matcher.group(1).trim() : "";
    }
}