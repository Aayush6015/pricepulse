package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.domain.event.PriceDropDetectedEvent;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.infrastructure.notification.AlertDispatcher;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.*;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.AlertNotificationRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.ContainerItemRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AlertNotificationServiceTest {

    @Mock private AlertNotificationRepository alertNotificationRepository;
    @Mock private ContainerItemRepository containerItemRepository;
    @Mock private StoreListingRepository storeListingRepository;
    @Mock private UserRepository userRepository;
    @Mock private AlertDispatcher alertDispatcher;

    private AlertNotificationService alertNotificationService;

    @BeforeEach
    void setUp() {
        alertNotificationService = new AlertNotificationService(
                alertNotificationRepository,
                containerItemRepository,
                storeListingRepository,
                userRepository,
                alertDispatcher
        );
    }

    @Test
    void shouldDispatchAndPersistAlertWhenNoRecentNotificationExists() {
        User user = new User("insaan@example.com", "hash");
        UserContainer container = new UserContainer(user, "Deals");
        CanonicalProduct hub = new CanonicalProduct("Kvetoo Sweater", "Sweaters", "Kvetoo", "GREEN_L");
        ContainerItem item = new ContainerItem(container, hub, new BigDecimal("1000.00"));
        StoreListing listing = new StoreListing(hub, StoreType.AMAZON, "B0FK3K6C2K", "https://www.amazon.in/dp/B0FK3K6C2K");

        PriceDropDetectedEvent event = new PriceDropDetectedEvent(
                10L, 20L, 30L, "Kvetoo Sweater", StoreType.AMAZON,
                "https://www.amazon.in/dp/B0FK3K6C2K", "aayush@example.com",
                new BigDecimal("949.00"), new BigDecimal("1000.00"), Instant.now()
        );

        when(alertNotificationRepository.findTopByContainerItemIdOrderBySentAtDesc(10L)).thenReturn(Optional.empty());
        when(containerItemRepository.findById(10L)).thenReturn(Optional.of(item));
        when(storeListingRepository.findById(20L)).thenReturn(Optional.of(listing));
        when(alertDispatcher.dispatch(event)).thenReturn(true);
        when(alertDispatcher.channelName()).thenReturn("LOG");

        alertNotificationService.onPriceDropDetected(event);

        verify(alertDispatcher).dispatch(event);
        verify(alertNotificationRepository).save(any(AlertNotification.class));
    }

    @Test
    void shouldSuppressDuplicateAlertDuringCooldownWhenPriceHasNotDroppedFurther() {
        User user = new User("aayush@example.com", "hash");
        UserContainer container = new UserContainer(user, "Deals");
        CanonicalProduct hub = new CanonicalProduct("Kvetoo Sweater", "Sweaters", "Kvetoo", "GREEN_L");
        ContainerItem item = new ContainerItem(container, hub, new BigDecimal("1000.00"));
        StoreListing listing = new StoreListing(hub, StoreType.AMAZON, "B0FK3K6C2K", "https://www.amazon.in/dp/B0FK3K6C2K");

        AlertNotification recent = new AlertNotification(
                item, listing, "aayush@example.com",
                new BigDecimal("949.00"), new BigDecimal("1000.00"), "LOG", "SENT"
        );
        ReflectionTestUtils.setField(recent, "sentAt", Instant.now().minus(Duration.ofHours(2)));

        PriceDropDetectedEvent event = new PriceDropDetectedEvent(
                10L, 20L, 30L, "Kvetoo Sweater", StoreType.AMAZON,
                "https://www.amazon.in/dp/B0FK3K6C2K", "aayush@example.com",
                new BigDecimal("949.00"), new BigDecimal("1000.00"), Instant.now()
        );

        when(alertNotificationRepository.findTopByContainerItemIdOrderBySentAtDesc(10L))
                .thenReturn(Optional.of(recent));

        alertNotificationService.onPriceDropDetected(event);

        verifyNoInteractions(alertDispatcher);
        verify(alertNotificationRepository, never()).save(any());
    }
}