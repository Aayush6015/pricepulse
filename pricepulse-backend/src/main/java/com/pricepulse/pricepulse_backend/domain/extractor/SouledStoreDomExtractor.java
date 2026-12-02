package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Locale;

@Component
public class SouledStoreDomExtractor implements DomExtractorStrategy {
    
    @Override 
    public StoreType supportedStore(){
        return StoreType.SOULED_STORE; 
    }

    @Override 
    public ScrapedProductData extract(Document doc) {
        String jsonLd = DomParsingUtils.findProductJsonLd(doc).orElse("");

        String title = DomParsingUtils.firstText(doc, "h1[class*=__titleSize]", "h1.fbold", "h1")
            .or(()->DomParsingUtils.extractJsonField(jsonLd, "name"))
            .orElseThrow(()->new DomExtractionException("The Souled store product title not found"));

        String priceText = DomParsingUtils.firstText(doc, 
            "div[class*=__splProductPrice]",
            "div[class*=__offer]",
            "span.offer-price"   
        )
            .or(()->DomParsingUtils.extractJsonField(jsonLd, "price"))
            .orElseThrow(()->new DomExtractionException("The Souled Store current price not found"));
        
        BigDecimal currentPrice = DomParsingUtils.parsePrice(priceText, "Souled Store currentPrice");

        BigDecimal mrp = DomParsingUtils.firstText(doc, "span[class*=__strikeDiscountPrice]","span.mrp-price")
            .flatMap(DomParsingUtils::parseOptionalPrice)
            .orElse(currentPrice);

        boolean inStock = determineStockStatus(doc,jsonLd);

        String category = DomParsingUtils.firstText(doc, "span[class*=__prodCat]","a.op_5 span", "p.product-category")
            .orElse("Apparel");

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

    private boolean determineStockStatus(Document doc, String jsonLd){
        if(doc.selectFirst("button[class*=__addToCardBtn]")!=null){
            return true;
        }
        
        String stockSignal = DomParsingUtils.firstText(doc, 
            "span[class*=__notifyCardlead]",
            "button[class*=__btnWidth]"
        )
        .or(()->DomParsingUtils.extractJsonField(jsonLd, "availability"))
        .orElse("");

        String normalized = stockSignal.toLowerCase(Locale.ROOT);
        return !normalized.contains("sold out")
            && !normalized.contains("out of stock")
            && !normalized.contains("outofstock");
    }
}
