package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.application.dto.TrackProductRequest;
import com.pricepulse.pricepulse_backend.application.dto.TrackedItemResponse;
import com.pricepulse.pricepulse_backend.domain.exception.DuplicateResourceException;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.*;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.*;
import org.springframework.context.ApplicationEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WatchlistServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private UserContainerRepository userContainerRepository;
    @Mock private ContainerItemRepository containerItemRepository;
    @Mock private CanonicalProductRepository canonicalProductRepository;
    @Mock private StoreListingRepository storeListingRepository;
    @Mock private PriceHistoryRepository priceHistoryRepository;
    @Mock private ProductIngestionService productIngestionService;
    @Mock private PriceAnalyticsService priceAnalyticsService;
    @Mock private AlertNotificationRepository alertNotificationRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    

    private WatchlistService watchlistService;

    @BeforeEach
    void setUp() {
        watchlistService = new WatchlistService(
            userRepository,
            userContainerRepository,
            containerItemRepository,
            canonicalProductRepository,
            storeListingRepository,
            priceHistoryRepository,
            alertNotificationRepository,
            productIngestionService,
            priceAnalyticsService,
            eventPublisher
    );
    }

    @Test
    void shouldIngestProductAndAddToUserContainer() {
        User user = new User("aayush@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 1L);

        UserContainer container = new UserContainer(user, "Winter Wardrobe");
        ReflectionTestUtils.setField(container, "id", 10L);

        CanonicalProduct hub = new CanonicalProduct("Kvetoo Sweater", "Sweaters", "Kvetoo", "GREEN_L");
        ReflectionTestUtils.setField(hub, "id", 50L);
        hub.setLowestCurrentPrice(new BigDecimal("949.00"));
        hub.setMovingAvg90(new BigDecimal("1150.00"));
        hub.setBestListingId(500L);

        StoreListing amazonListing = new StoreListing(hub, StoreType.AMAZON, "B0FK3K6C2K", "https://www.amazon.in/dp/B0FK3K6C2K");
        ReflectionTestUtils.setField(amazonListing, "id", 500L);
        amazonListing.setCurrentPrice(new BigDecimal("949.00"));
        amazonListing.setInStock(true);

        ResolvedListingResult resolution = new ResolvedListingResult(hub, amazonListing, true, false);

        when(userContainerRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(container));
        when(productIngestionService.ingestUrl("https://www.amazon.in/dp/B0FK3K6C2K")).thenReturn(resolution);
        when(containerItemRepository.existsByContainerIdAndCanonicalProductId(10L, 50L)).thenReturn(false);
        when(containerItemRepository.save(any(ContainerItem.class))).thenAnswer(inv -> {
            ContainerItem saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 900L);
            return saved;
        });
        when(canonicalProductRepository.findById(50L)).thenReturn(Optional.of(hub));
        when(storeListingRepository.findByCanonicalProductId(50L)).thenReturn(List.of(amazonListing));

        TrackedItemResponse response = watchlistService.trackProductInContainer(
                1L, 10L, new TrackProductRequest("https://www.amazon.in/dp/B0FK3K6C2K", new BigDecimal("1000.00"))
        );

        assertEquals(900L, response.itemId());
        assertEquals(50L, response.canonicalProductId());
        assertTrue(response.targetMet());
        assertEquals(1, response.storeListings().size());
        verify(priceAnalyticsService).updateAnalyticsAndSchedule(resolution, null);
    }

    @Test
    void shouldRejectDuplicateProductInSameContainer() {
        User user = new User("aayush@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 1L);
        UserContainer container = new UserContainer(user, "Winter Wardrobe");
        ReflectionTestUtils.setField(container, "id", 10L);

        CanonicalProduct hub = new CanonicalProduct("Kvetoo Sweater", "Sweaters", "Kvetoo", "GREEN_L");
        ReflectionTestUtils.setField(hub, "id", 50L);
        StoreListing listing = new StoreListing(hub, StoreType.AMAZON, "B0FK3K6C2K", "https://www.amazon.in/dp/B0FK3K6C2K");

        when(userContainerRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(container));
        when(productIngestionService.ingestUrl(any())).thenReturn(new ResolvedListingResult(hub, listing, false, true));
        when(containerItemRepository.existsByContainerIdAndCanonicalProductId(10L, 50L)).thenReturn(true);

        assertThrows(DuplicateResourceException.class, () ->
                watchlistService.trackProductInContainer(
                        1L, 10L, new TrackProductRequest("https://www.amazon.in/dp/B0FK3K6C2K", new BigDecimal("1000.00"))
                )
        );
        verify(containerItemRepository, never()).save(any());
    }

    @Test
    void shouldRemoveItemAndSyncWatcherCount() {
        User user = new User("aayush@example.com", "hash");
        ReflectionTestUtils.setField(user, "id", 1L);
        UserContainer container = new UserContainer(user, "Winter Wardrobe");
        ReflectionTestUtils.setField(container, "id", 10L);
        CanonicalProduct hub = new CanonicalProduct("Kvetoo Sweater", "Sweaters", "Kvetoo", "GREEN_L");
        ReflectionTestUtils.setField(hub, "id", 50L);

        ContainerItem item = new ContainerItem(container, hub, new BigDecimal("1000.00"));
        ReflectionTestUtils.setField(item, "id", 900L);

        when(userContainerRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(container));
        when(containerItemRepository.findById(900L)).thenReturn(Optional.of(item));

        watchlistService.removeTrackedItem(1L, 10L, 900L);

        verify(containerItemRepository).delete(item);
        verify(priceAnalyticsService).syncWatcherCount(50L);
    }
}