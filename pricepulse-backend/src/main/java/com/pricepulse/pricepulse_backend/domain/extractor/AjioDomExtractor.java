package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;
import org.springframework.scheduling.support.ScheduledTaskObservationDocumentation;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;

@Component
public class AjioDomExtractor implements DomExtractorStrategy{
    
    @Override 
    public StoreType supportedStore(){
        return StoreType.AJIO;
    }

    @Override 
    public ScrapedProductData extract(Document doc){
        String jsonLd = DomParsingUtils.findProductJsonLd(doc).orElse("");

        String brand = DomParsingUtils.firstText(doc, "h2.brand-name", ".brand-name")
            .or(()->DomParsingUtils.extractJsonField(jsonLd, "brand"))
            .orElse("Unknown");

        String name = DomParsingUtils.firstText(doc, "h1.prod-name",".prod-name")
            .or(()->DomParsingUtils.extractJsonField(jsonLd, "name"))
            .orElseThrow(()->new DomExtractionException("Ajio product title not found"));

        String fullTitle = name.toLowerCase(Locale.ROOT).startsWith(brand.toLowerCase(Locale.ROOT))
            ? name
            : brand + " " + name;

        String priceText = DomParsingUtils.firstText(doc, "div.prod-sp",".prod-price-section .prod-sp")
            .or(()->DomParsingUtils.extractJsonField(jsonLd, "price"))
            .orElseThrow(()->new DomExtractionException("Ajio current price not found "));
        
        BigDecimal currentPrice = DomParsingUtils.parsePrice(priceText, "Ajio currentPrice");

        BigDecimal mrp = DomParsingUtils.firstText(doc, "span.prod-cp",".prod-cp")
            .flatMap(DomParsingUtils::parseOptionalPrice)
            .orElse(currentPrice);

        String availability = DomParsingUtils.extractJsonField(jsonLd, "availability").orElse("InStock");
        boolean inStock = !availability.toLowerCase(Locale.ROOT).contains("outofstock")
            && doc.selectFirst(".out-of-stock-msg, .prod-out-of-stock") == null;

        String category = DomParsingUtils.firstText(doc, 
            "nav.breadcrumbs-section a:nth-last-of-type(2)",
            "nav[aria-label-Bradcrumb] a:nth-last-of-type(2)",
            "ul.breadcrumb-sec li:nth-last-child(2) a"
        )
        .orElse("Apparel");

        return new ScrapedProductData(
            fullTitle,
            currentPrice,
            mrp,
            inStock,
            brand,
            category,
            DomParsingUtils.extractVariantAttributes(fullTitle)
        );

    }
}
