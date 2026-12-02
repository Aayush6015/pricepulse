package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Optional;

@Component
public class MyntraDomExtractor implements DomExtractorStrategy{
    
    @Override 
    public StoreType supportedStore(){
        return StoreType.MYNTRA;
    }

    @Override 
    public ScrapedProductData extract(Document doc){
        String jsonLd = DomParsingUtils.findProductJsonLd(doc).orElse("");
        String myxPayload = findMyxStateJson(doc).orElse("");

        String brand = DomParsingUtils.firstText(doc, "h1.pdp-title")
            .or(() -> DomParsingUtils.extractJsonField(jsonLd, "brand"))
            .or(()->DomParsingUtils.extractJsonField(myxPayload, "brandName"))
            .orElse("Unknown");

        String name = DomParsingUtils.firstText(doc, "h1.pdp-name")
        .or(()->DomParsingUtils.extractJsonField(jsonLd, "name"))
        .or(()->DomParsingUtils.extractJsonField(myxPayload, "name"))
        .orElseThrow(()->new DomExtractionException("Myntra product title not found"));

        String fullTitle = name.toLowerCase(Locale.ROOT).startsWith(brand.toLowerCase(Locale.ROOT))
        ? name
        : brand + " " + name;

        String priceText = DomParsingUtils.firstText(doc, "span.pdp-price strong", "span.pdp-price")
            .or(()->DomParsingUtils.extractJsonField(jsonLd, "price"))
            .or(()->DomParsingUtils.extractJsonField(myxPayload, "discounted"))
            .or(()->DomParsingUtils.extractJsonField(myxPayload, "price"))
            .orElseThrow(()-> new DomExtractionException("Myntra current price not found"));

        BigDecimal currentPrice = DomParsingUtils.parsePrice(priceText,"Myntra current price");

        BigDecimal mrp = DomParsingUtils.firstText(doc, "span.pdp-mrp s", "span.pdp-mrp")
            .or(()->DomParsingUtils.extractJsonField(myxPayload, "mrp"))
            .flatMap(DomParsingUtils::parseOptionalPrice)
            .orElse(currentPrice);

        String availability = DomParsingUtils.extractJsonField(jsonLd, "availability").orElse("InStock");
        boolean inStock = !availability.toLowerCase(Locale.ROOT).contains("outofstock")
            && !myxPayload.contains("\"outOfStock\":true")
            && doc.selectFirst(".pdp-out-of-stock") == null;

        String category = DomParsingUtils.firstText(doc,"div.breadcrumbs-container a:nth-last-of-type(2)")
            .or(()->DomParsingUtils.extractJsonField(myxPayload, "articleType"))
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

    private Optional<String> findMyxStateJson(Document doc){
        for(Element script : doc.select("script")){
            String data = script.data();
            if(data.contains("window.__myx")){
                return Optional.of(data);
            }
        }
        return Optional.empty();
    }
}
