package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.ContainerItem;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.User;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.UserContainer;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.CanonicalProductRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.ContainerItemRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.PriceHistoryRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PriceAnalyticsServiceTest {

    @Mock
    private PriceHistoryRepository priceHistoryRepository;

    @Mock
    private CanonicalProductRepository canonicalProductRepository;

    @Mock
    private StoreListingRepository storeListingRepository;

    @Mock
    private ContainerItemRepository containerItemRepository;

    private PriceAnalyticsService analyticsService;

    @BeforeEach
    void setUp() {
        analyticsService = new PriceAnalyticsService(
                priceHistoryRepository,
                canonicalProductRepository,
                storeListingRepository,
                containerItemRepository
        );
    }

    @Test
    void shouldComputeMovingAvg90PromoteToFastAndTriggerTargetAlert() {
        CanonicalProduct hub = new CanonicalProduct("Kvetoo Sweater", "Sweaters", "Kvetoo", "GREEN_L");
        ReflectionTestUtils.setField(hub, "id", 1L);

        StoreListing listing = new StoreListing(hub, StoreType.AMAZON, "B0FK3K6C2K", "https://www.amazon.in/dp/B0FK3K6C2K");
        listing.setCurrentPrice(new BigDecimal("949.00"));
        listing.setInStock(true);

        UserContainer container = new UserContainer(new User("aayush@example.com", "hash"), "Winter Wardrobe");
        ContainerItem subscription = new ContainerItem(container, hub, new BigDecimal("1000.00"));

        when(priceHistoryRepository.findPricesByCanonicalProductIdSince(eq(1L), any(Instant.class)))
                .thenReturn(List.of(new BigDecimal("1299.00"), new BigDecimal("1099.00"), new BigDecimal("949.00")));
        when(containerItemRepository.countByCanonicalProductId(1L)).thenReturn(1L);
        when(containerItemRepository.findByCanonicalProductIdAndAlertEnabledTrue(1L))
                .thenReturn(List.of(subscription));

        ResolvedListingResult resolution = new ResolvedListingResult(hub, listing, false, true);
        List<ContainerItem> triggered = analyticsService.updateAnalyticsAndSchedule(resolution, new BigDecimal("1099.00"));

        assertEquals(new BigDecimal("1115.67"), hub.getMovingAvg90());
        assertEquals(1, hub.getActiveWatcherCount());
        assertEquals(PollingTier.FAST, listing.getPollingTier());
        assertNotNull(listing.getNextCheckAt());
        assertEquals(1, triggered.size());
        verify(canonicalProductRepository).save(hub);
        verify(storeListingRepository).save(listing);
    }

    @Test
    void shouldPausePollingWhenProductHasZeroWatchers() {
        CanonicalProduct hub = new CanonicalProduct("Unwatched Item", "General", "BrandX", "");
        ReflectionTestUtils.setField(hub, "id", 2L);

        StoreListing listing = new StoreListing(hub, StoreType.FLIPKART, "ITM999", "https://www.flipkart.com/x/p/ITM999");
        listing.setCurrentPrice(new BigDecimal("500.00"));
        listing.setInStock(true);

        when(priceHistoryRepository.findPricesByCanonicalProductIdSince(eq(2L), any(Instant.class)))
                .thenReturn(List.of(new BigDecimal("500.00")));
        when(containerItemRepository.countByCanonicalProductId(2L)).thenReturn(0L);
        when(containerItemRepository.findByCanonicalProductIdAndAlertEnabledTrue(2L)).thenReturn(List.of());

        analyticsService.updateAnalyticsAndSchedule(new ResolvedListingResult(hub, listing, false, true), new BigDecimal("500.00"));

        assertEquals(PollingTier.PAUSED, listing.getPollingTier());
        assertNull(listing.getNextCheckAt());
    }
}