package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.domain.exception.ScrapingException;
import com.pricepulse.pricepulse_backend.domain.extractor.DomExtractionService;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.domain.normalizer.UrlNormalizationService;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.scraping.StoreHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductIngestionServiceTest {

    @Mock
    private UrlNormalizationService urlNormalizationService;

    @Mock
    private StoreHttpClient storeHttpClient;

    @Mock
    private DomExtractionService domExtractionService;

    @Mock
    private EntityResolutionService entityResolutionService;

    private ProductIngestionService ingestionService;

    @BeforeEach
    void setUp() {
        ingestionService = new ProductIngestionService(
                urlNormalizationService,
                storeHttpClient,
                domExtractionService,
                entityResolutionService
        );
    }

    @Test
    void shouldExecuteFullIngestionPipelineFromRawUrlToResolvedProduct() {
        String rawUrl = "https://www.amazon.in/dp/B0FK3K6C2K?ref=share";
        NormalizedLink normalized = new NormalizedLink(
                StoreType.AMAZON,
                "B0FK3K6C2K",
                "https://www.amazon.in/dp/B0FK3K6C2K"
        );
        String html = "<html><body><span id='productTitle'>Kvetoo Sweater</span></body></html>";
        ScrapedProductData scraped = new ScrapedProductData(
                "Kvetoo Sweater",
                new BigDecimal("949.00"),
                new BigDecimal("3499.00"),
                true,
                "Kvetoo",
                "Sweaters",
                "GREEN_L"
        );
        CanonicalProduct hub = new CanonicalProduct("Kvetoo Sweater", "Sweaters", "Kvetoo", "GREEN_L");
        StoreListing listing = new StoreListing(hub, StoreType.AMAZON, "B0FK3K6C2K", normalized.canonicalUrl());
        ResolvedListingResult expected = new ResolvedListingResult(hub, listing, true, false);

        when(urlNormalizationService.normalize(rawUrl)).thenReturn(normalized);
        when(storeHttpClient.fetchHtml(StoreType.AMAZON, normalized.canonicalUrl())).thenReturn(html);
        when(domExtractionService.extract(StoreType.AMAZON, html)).thenReturn(scraped);
        when(entityResolutionService.resolveAndPersist(normalized, scraped)).thenReturn(expected);

        ResolvedListingResult actual = ingestionService.ingestUrl(rawUrl);

        assertSame(expected, actual);
        verify(urlNormalizationService).normalize(rawUrl);
        verify(storeHttpClient).fetchHtml(StoreType.AMAZON, normalized.canonicalUrl());
        verify(domExtractionService).extract(StoreType.AMAZON, html);
        verify(entityResolutionService).resolveAndPersist(normalized, scraped);
    }

    @Test
    void shouldAbortPipelineWhenHttpFetchThrowsScrapingException() {
        String rawUrl = "https://www.flipkart.com/item/p/MOB123";
        NormalizedLink normalized = new NormalizedLink(
                StoreType.FLIPKART,
                "MOB123",
                "https://www.flipkart.com/item/p/MOB123"
        );

        when(urlNormalizationService.normalize(rawUrl)).thenReturn(normalized);
        when(storeHttpClient.fetchHtml(StoreType.FLIPKART, normalized.canonicalUrl()))
                .thenThrow(new ScrapingException("Rate limited", 429));

        assertThrows(ScrapingException.class, () -> ingestionService.ingestUrl(rawUrl));
        verifyNoInteractions(domExtractionService, entityResolutionService);
    }
}