package com.pricepulse.pricepulse_backend.infrastructure.scheduling;

import com.pricepulse.pricepulse_backend.application.service.PriceAnalyticsService;
import com.pricepulse.pricepulse_backend.application.service.ProductIngestionService;
import com.pricepulse.pricepulse_backend.application.service.ResolvedListingResult;
import com.pricepulse.pricepulse_backend.domain.exception.ScrapingException;
import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PricePollingSchedulerTest {

    @Mock
    private StoreListingRepository storeListingRepository;

    @Mock
    private ProductIngestionService productIngestionService;

    @Mock
    private PriceAnalyticsService priceAnalyticsService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private PricePollingScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new PricePollingScheduler(
                storeListingRepository,
                productIngestionService,
                priceAnalyticsService,
                eventPublisher
        );
    }

    @Test
    void shouldApplySlowBackoffOnRateLimitAndContinuePollingOtherStores() {
        CanonicalProduct hub = new CanonicalProduct("Test Item", "General", "Brand", "");
        StoreListing blockedAmazon = new StoreListing(hub, StoreType.AMAZON, "B0BLOCKED1", "https://www.amazon.in/dp/B0BLOCKED1");
        blockedAmazon.setCurrentPrice(new BigDecimal("999.00"));

        StoreListing healthyFlipkart = new StoreListing(hub, StoreType.FLIPKART, "MOBHEALTHY1", "https://www.flipkart.com/x/p/MOBHEALTHY1");
        healthyFlipkart.setCurrentPrice(new BigDecimal("950.00"));

        when(storeListingRepository.findTop50ByPollingTierNotAndNextCheckAtLessThanEqualOrderByNextCheckAtAsc(
                eq(PollingTier.PAUSED), any(Instant.class)))
                .thenReturn(List.of(blockedAmazon, healthyFlipkart));

        when(productIngestionService.refreshListing(blockedAmazon))
                .thenThrow(new ScrapingException("Rate limited", 429));

        ResolvedListingResult successResult = new ResolvedListingResult(hub, healthyFlipkart, false, true);
        when(productIngestionService.refreshListing(healthyFlipkart)).thenReturn(successResult);
        when(priceAnalyticsService.updateAnalyticsAndSchedule(successResult, new BigDecimal("950.00")))
                .thenReturn(List.of());

        scheduler.pollDueListings();

        assertEquals(PollingTier.SLOW, blockedAmazon.getPollingTier());
        assertNotNull(blockedAmazon.getNextCheckAt());
        verify(storeListingRepository).save(blockedAmazon);
        verify(priceAnalyticsService).updateAnalyticsAndSchedule(successResult, new BigDecimal("950.00"));
        verifyNoInteractions(eventPublisher);
    }
}