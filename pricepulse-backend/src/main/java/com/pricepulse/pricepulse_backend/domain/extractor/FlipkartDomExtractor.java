package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;

@Component
public class FlipkartDomExtractor implements DomExtractorStrategy {

    @Override
    public StoreType supportedStore() {
        return StoreType.FLIPKART;
    }

    @Override
    public ScrapedProductData extract(Document doc) {
        String jsonLd = DomParsingUtils.findProductJsonLd(doc).orElse("");

        String title = DomParsingUtils.firstText(doc, "span.VU-ZEz", "span.B_NuCI", "h1")
                .or(() -> DomParsingUtils.extractJsonField(jsonLd, "name"))
                .orElseThrow(() -> new DomExtractionException("Flipkart product title not found"));

        String priceText = DomParsingUtils.firstText(
                        doc,
                        "div.Nx9bqj.CxhGGd",
                        "div.Nx9bqj",
                        "div._30jeq3._16Jk6d",
                        "div[font=default-fk-font-m]:matchesOwn(^₹)",
                        "div:matchesOwn(^₹\\s*[0-9,]+$)"
                )
                .or(() -> DomParsingUtils.extractJsonField(jsonLd, "price"))
                .orElseThrow(() -> new DomExtractionException("Flipkart current price not found"));
        BigDecimal currentPrice = DomParsingUtils.parsePrice(priceText, "Flipkart currentPrice");

        BigDecimal mrp = DomParsingUtils.firstText(doc, "div.yRaY8j", "div._3I9_wc._2p6lqe")
                .flatMap(DomParsingUtils::parseOptionalPrice)
                .orElse(currentPrice);

        String stockBanner = DomParsingUtils.firstText(
                        doc,
                        "div.Z8JjpR",
                        "div._16FRp0",
                        "div:matchesOwn(^Sold Out$)",
                        "div:matchesOwn(^SOLD OUT$)",
                        "div:matchesOwn(^Currently Unavailable$)"
                )
                .or(() -> DomParsingUtils.extractJsonField(jsonLd, "availability"))
                .orElse("");
        boolean inStock = !stockBanner.toLowerCase(Locale.ROOT).contains("sold out")
                && !stockBanner.toLowerCase(Locale.ROOT).contains("unavailable")
                && !stockBanner.toLowerCase(Locale.ROOT).contains("outofstock");

        String brand = DomParsingUtils.firstText(doc, "span.mEh187", "span.G6XhRU")
                .or(() -> DomParsingUtils.extractJsonField(jsonLd, "brand"))
                .orElseGet(() -> title.split("\\s+")[0]);

        String category = DomParsingUtils.firstText(doc, "div._7dPnhA a:nth-of-type(2)", "div._1MR4o5 a:nth-of-type(2)")
                .orElse("General");

        return new ScrapedProductData(
                title,
                currentPrice,
                mrp,
                inStock,
                brand,
                category,
                DomParsingUtils.extractVariantAttributes(title)
        );
    }
}