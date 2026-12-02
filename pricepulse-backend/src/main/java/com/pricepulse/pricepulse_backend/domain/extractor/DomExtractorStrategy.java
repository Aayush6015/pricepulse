package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.nodes.Document;

public interface DomExtractorStrategy {

    StoreType supportedStore();
    ScrapedProductData extract(Document document);
    
}
