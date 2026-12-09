package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class SouledStoreDomExtractor implements DomExtractorStrategy {

    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d[\\d,]*(?:\\.\\d+)?)");

    @Override
    public StoreType supportedStore() {
        return StoreType.SOULED_STORE;
    }

    @Override
    public ScrapedProductData extract(Document document) {
        if (document == null) {
            throw new DomExtractionException("The Souled Store response HTML is null");
        }

        String pricingJson = extractEmbeddedScriptData(document, "#__PRICEPULSE_SOULED_STORE_PRICING__");
        String inventoryJson = extractEmbeddedScriptData(document, "#__PRICEPULSE_SOULED_STORE_INVENTORY__");

        String rawTitle = extractTitle(document);
        if (rawTitle.isBlank()) {
            throw new DomExtractionException("The Souled Store product title not found");
        }

        String category = firstNonBlank(
                firstNonBlankElementText(
                        document,
                        "[class*=\"prodCat\"]",
                        "a[href^=\"/explore/\"] span",
                        "[class*=\"category\"]"
                ),
                "Apparel"
        );

        String title = buildDescriptiveTitle(rawTitle, category);

        BigDecimal currentPrice = extractCurrentPrice(document, pricingJson);
        if (currentPrice == null) {
            throw new DomExtractionException("The Souled Store current price not found");
        }

        BigDecimal mrp = extractMrp(document, pricingJson, currentPrice);
        boolean inStock = extractInStock(document, inventoryJson);

        return new ScrapedProductData(
                title,
                currentPrice,
                mrp,
                inStock,
                "The Souled Store",
                category,
                DomParsingUtils.extractVariantAttributes(title)
        );
    }

    private String buildDescriptiveTitle(String rawTitle, String category) {
        if (category == null || category.isBlank() || category.equalsIgnoreCase("Apparel")) {
            return rawTitle;
        }
        if (rawTitle.toLowerCase(Locale.ROOT).contains(category.toLowerCase(Locale.ROOT))) {
            return rawTitle;
        }
        return rawTitle + " - " + category;
    }

    private String extractTitle(Document document) {
        String domTitle = firstNonBlankElementText(
                document,
                "[class*=\"titleSize\"]",
                "[class*=\"productTitle\"]",
                "h1.fbold",
                "h1"
        );
        if (!domTitle.isBlank()) {
            return domTitle;
        }

        String ogTitle = metaContent(document, "og:title");
        if (!ogTitle.isBlank()) {
            return cleanPageTitle(ogTitle);
        }

        String docTitle = document.title();
        if (!docTitle.isBlank()) {
            String cleaned = cleanPageTitle(docTitle);
            if (cleaned.contains("-") && !cleaned.contains(" ")) {
                return humanizeSlug(cleaned);
            }
            return cleaned;
        }

        return "";
    }

    private String cleanPageTitle(String rawTitle) {
        return rawTitle
                .replaceFirst("(?i)^Buy\\s+", "")
                .replaceFirst("(?i)\\s*(?:Online)?\\s*\\|\\s*The Souled Store.*$", "")
                .trim();
    }

    private String humanizeSlug(String slug) {
        return Arrays.stream(slug.split("-"))
                .filter(part -> !part.isBlank())
                .map(word -> Character.toUpperCase(word.charAt(0)) + word.substring(1).toLowerCase(Locale.ROOT))
                .collect(Collectors.joining(" "));
    }

    private BigDecimal extractCurrentPrice(Document document, String pricingJson) {
        BigDecimal splPrice = extractJsonDecimal(pricingJson, "spl_price");
        if (splPrice != null) {
            return splPrice;
        }

        BigDecimal basePrice = extractJsonDecimal(pricingJson, "price");
        if (basePrice != null) {
            return basePrice;
        }

        String domPriceText = firstNonBlankElementText(
                document,
                "[class*=\"splProductPrice\"]",
                "[class*=\"nonmembershipProductPrice\"]",
                "[class*=\"leftPrice\"]"
        );
        return parsePriceText(domPriceText);
    }

    private BigDecimal extractMrp(Document document, String pricingJson, BigDecimal currentPrice) {
        BigDecimal apiMrp = extractJsonDecimal(pricingJson, "mrp");
        if (apiMrp != null && apiMrp.compareTo(currentPrice) >= 0) {
            return apiMrp;
        }

        String domMrpText = firstNonBlankElementText(
                document,
                "[class*=\"strikeDiscountPrice\"]",
                "[class*=\"strikePrice\"]",
                "[class*=\"mrp\"]",
                "s",
                "del"
        );
        BigDecimal domMrp = parsePriceText(domMrpText);
        if (domMrp != null && domMrp.compareTo(currentPrice) >= 0) {
            return domMrp;
        }

        return currentPrice;
    }

    private boolean extractInStock(Document document, String inventoryJson) {
        if (!inventoryJson.isBlank() && !inventoryJson.equals("{}")) {
            String primaryInventory = inventoryJson.replaceFirst("(?s)\"color_group_details\"\\s*:.*$", "");
            if (hasPositiveIntField(primaryInventory, "stock")
                    || hasPositiveIntField(primaryInventory, "qty")
                    || hasPositiveIntField(primaryInventory, "prod_qty")) {
                return true;
            }
            if (primaryInventory.contains("\"stock\"")) {
                return false;
            }
        }

        String fullTextLower = document.text().toLowerCase(Locale.ROOT);
        boolean explicitlySoldOut = document.selectFirst("[class*=\"notifyCardLead\"]") != null
                || fullTextLower.contains("currently sold out")
                || fullTextLower.contains("out of stock");
        return !explicitlySoldOut;
    }

    private String extractEmbeddedScriptData(Document document, String selector) {
        Element script = document.selectFirst(selector);
        return script != null ? script.data().trim() : "";
    }

    private BigDecimal extractJsonDecimal(String json, String key) {
        if (json == null || json.isBlank()) {
            return null;
        }
        Pattern pattern = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"?(\\d+(?:\\.\\d+)?)\"?");
        Matcher matcher = pattern.matcher(json);
        if (!matcher.find()) {
            return null;
        }
        try {
            BigDecimal scaled = new BigDecimal(matcher.group(1)).setScale(2, RoundingMode.HALF_UP);
            return scaled.compareTo(BigDecimal.ZERO) > 0 ? scaled : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean hasPositiveIntField(String json, String key) {
        Pattern pattern = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"?(\\d+)\"?");
        Matcher matcher = pattern.matcher(json);
        while (matcher.find()) {
            if (Integer.parseInt(matcher.group(1)) > 0) {
                return true;
            }
        }
        return false;
    }

    private BigDecimal parsePriceText(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Matcher matcher = NUMBER_PATTERN.matcher(raw);
        if (!matcher.find()) {
            return null;
        }
        String normalized = matcher.group(1).replace(",", "");
        try {
            BigDecimal value = new BigDecimal(normalized).setScale(2, RoundingMode.HALF_UP);
            return value.compareTo(BigDecimal.ZERO) > 0 ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String firstNonBlankElementText(Document doc, String... selectors) {
        for (String selector : selectors) {
            Element el = doc.selectFirst(selector);
            if (el != null && !el.text().isBlank()) {
                return el.text().trim();
            }
        }
        return "";
    }

    private String metaContent(Document doc, String property) {
        Element meta = doc.selectFirst("meta[property=\"" + property + "\"], meta[name=\"" + property + "\"]");
        return meta != null ? meta.attr("content").trim() : "";
    }

    private String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v.trim();
            }
        }
        return "";
    }
}