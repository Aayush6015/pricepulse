package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Service
public class DomExtractionService {
    
    private final Map<StoreType, DomExtractorStrategy> strategyMap = new EnumMap<>(StoreType.class);

    public DomExtractionService(List <DomExtractorStrategy> strategies){
        for(DomExtractorStrategy strategy : strategies)
        {
            strategyMap.put(strategy.supportedStore(),strategy);
        }
    }

    public ScrapedProductData extract(StoreType storeType, String rawHtml){
        if(rawHtml == null || rawHtml.isBlank()){
            throw new DomExtractionException("HTML payload cannot be empty for store " + storeType);
        }
        DomExtractorStrategy strategy = strategyMap.get(storeType);
        if(strategy == null){
            throw new DomExtractionException("No DOM extractor configured for store: " + storeType);
        }

        Document document = Jsoup.parse(rawHtml);
        return strategy.extract(document);
    }

}
