package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.domain.extractor.DomExtractionService;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.normalizer.UrlNormalizationService;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.scraping.StoreHttpClient;
import org.springframework.stereotype.Service;

@Service
public class ProductIngestionService {

    private final UrlNormalizationService urlNormalizationService;
    private final StoreHttpClient storeHttpClient;
    private final DomExtractionService domExtractionService;
    private final EntityResolutionService entityResolutionService;

    public ProductIngestionService(
            UrlNormalizationService urlNormalizationService,
            StoreHttpClient storeHttpClient,
            DomExtractionService domExtractionService,
            EntityResolutionService entityResolutionService) {
        this.urlNormalizationService = urlNormalizationService;
        this.storeHttpClient = storeHttpClient;
        this.domExtractionService = domExtractionService;
        this.entityResolutionService = entityResolutionService;
    }

    public ResolvedListingResult ingestUrl(String rawUrl) {
        NormalizedLink normalizedLink = urlNormalizationService.normalize(rawUrl);
        String html = storeHttpClient.fetchHtml(normalizedLink.storeType(), normalizedLink.canonicalUrl());
        ScrapedProductData scrapedData = domExtractionService.extract(normalizedLink.storeType(), html);
        return entityResolutionService.resolveAndPersist(normalizedLink, scrapedData);

    }

    public ResolvedListingResult refreshListing(StoreListing listing) {
        NormalizedLink canonicalLink = new NormalizedLink(
                listing.getStoreName(),
                listing.getExternalItemId(),
                listing.getCanonicalUrl());

        String html = storeHttpClient.fetchHtml(canonicalLink.storeType(),canonicalLink.canonicalUrl());
        ScrapedProductData scrapedData = domExtractionService.extract(canonicalLink.storeType(), html);
        return entityResolutionService.resolveAndPersist(canonicalLink, scrapedData);
    }

}
