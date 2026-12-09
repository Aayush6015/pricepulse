package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Component
public class AmazonDomExtractor implements DomExtractorStrategy {
    @Override
    public StoreType supportedStore() {
        return StoreType.AMAZON;
    }

    @Override
    public ScrapedProductData extract(Document doc) {
        String title = DomParsingUtils.firstText(doc, "#productTitle", "h1#title span")
                .orElseThrow(() -> new DomExtractionException("Amazon product title not found"));

        String priceText = DomParsingUtils.firstText(
                doc,
                "#corePriceDisplay_desktop_feature_div .a-price .a-offscreen",
                "#corePriceDisplay_desktop_feature_div .a-price-whole",
                ".apexPriceToPay .a-offscreen",
                ".a-price .a-offscreen")
                .orElseThrow(() -> new DomExtractionException("Amazon current price not found"));

        BigDecimal currentPrice = DomParsingUtils.parsePrice(priceText, "Amazon currentPrice");

        BigDecimal mrp = DomParsingUtils
                .firstText(doc, ".basisPrice .a-offscreen", "span.a-price.a-text-price .a-offscreen")
                .flatMap(DomParsingUtils::parseOptionalPrice)
                .orElse(currentPrice);

        String availability = DomParsingUtils.firstText(doc, "#availability span", "#availability").orElse("In stock");
        boolean inStock = !availability.toLowerCase(Locale.ROOT).contains("unavailable")
                && !availability.toLowerCase(Locale.ROOT).contains("out of stock");

        String brand = extractAmazonBrand(doc);

        String category = DomParsingUtils.firstText(doc, "#wayfinding-breadcrumbs_feature_div ul li:last-child a")
                .orElse("General");

        String variants = extractAmazonVariants(doc, title);

        return new ScrapedProductData(
                title,
                currentPrice,
                mrp,
                inStock,
                brand,
                category,
                variants);
    }

    private String extractAmazonBrand(Document doc) {
        Optional<String> primaryBrand = DomParsingUtils.firstText(
                doc,
                "#bylineInfo",
                "a#brand",
                "tr.po-brand td.a-span9 span",
                ".brand-snapshot-flex-row > p > span.a-text-bold",
                ".brand-snapshot-card-content .brand-snapshot-flex-row > p span");

        if (primaryBrand.isPresent()) {
            String cleaned = cleanBrandText(primaryBrand.get());
            if (!cleaned.isBlank()) {
                return cleaned;
            }
        }

        // Fallback for Technical/Product Details tables when a-cardui is client-rendered
        for (Element row : doc.select("#productDetails_techSpec_section_1 tr, #productDetails_detailBullets_sections1 tr, .prodDetTable tr")) {
            Element header = row.selectFirst("th");
            Element value = row.selectFirst("td");
            if (header != null && value != null && header.text().trim().equalsIgnoreCase("Brand")) {
                String cleaned = cleanBrandText(value.text());
                if (!cleaned.isBlank()) {
                    return cleaned;
                }
            }
        }

        return "Unknown";
    }

    private String cleanBrandText(String raw) {
        return raw.replace('\u00A0', ' ')
                .replaceFirst("(?i)^Brand\\s*:\\s*", "")
                .replaceFirst("(?i)^Visit the\\s+", "")
                .replaceFirst("(?i)\\s+Store$", "")
                .trim();
    }

    private String extractAmazonVariants(Document doc, String title) {
        List<String> swatchTokens = new ArrayList<>();
        DomParsingUtils
                .firstText(doc, "#variation_color_name .selection",
                        "#inline-twister-expanded-dimension-text-color_name")
                .ifPresent(color -> swatchTokens.add(color.trim().replaceAll("\\s+", "_").toUpperCase(Locale.ROOT)));
        DomParsingUtils
                .firstText(doc, "#variation_size_name .selection", "#inline-twister-expanded-dimension-text-size_name")
                .ifPresent(size -> swatchTokens.add(size.trim().replaceAll("\\s+", "_").toUpperCase(Locale.ROOT)));

        if (!swatchTokens.isEmpty()) {
            return String.join("_", swatchTokens);
        }
        return DomParsingUtils.extractVariantAttributes(title);
    }
}