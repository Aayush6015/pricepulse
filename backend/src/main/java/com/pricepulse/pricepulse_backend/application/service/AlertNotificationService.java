package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.application.dto.AlertNotificationResponse;
import com.pricepulse.pricepulse_backend.domain.event.PriceDropDetectedEvent;
import com.pricepulse.pricepulse_backend.domain.exception.ResourceNotFoundException;
import com.pricepulse.pricepulse_backend.infrastructure.notification.AlertDispatcher;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.AlertNotification;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.ContainerItem;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.AlertNotificationRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.ContainerItemRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
public class AlertNotificationService {

    private static final Logger log = LoggerFactory.getLogger(AlertNotificationService.class);
    private static final Duration ALERT_COOLDOWN = Duration.ofHours(24);

    private final AlertNotificationRepository alertNotificationRepository;
    private final ContainerItemRepository containerItemRepository;
    private final StoreListingRepository storeListingRepository;
    private final UserRepository userRepository;
    private final AlertDispatcher alertDispatcher;

    public AlertNotificationService(
            AlertNotificationRepository alertNotificationRepository,
            ContainerItemRepository containerItemRepository,
            StoreListingRepository storeListingRepository,
            UserRepository userRepository,
            AlertDispatcher alertDispatcher
    ) {
        this.alertNotificationRepository = alertNotificationRepository;
        this.containerItemRepository = containerItemRepository;
        this.storeListingRepository = storeListingRepository;
        this.userRepository = userRepository;
        this.alertDispatcher = alertDispatcher;
    }

    @EventListener
    @Transactional
    public void onPriceDropDetected(PriceDropDetectedEvent event) {
        if (isWithinCooldownWithoutFurtherDrop(event)) {
            log.debug("Skipping duplicate alert for containerItemId={} (cooldown active)", event.containerItemId());
            return;
        }

        ContainerItem item = containerItemRepository.findById(event.containerItemId()).orElse(null);
        StoreListing listing = storeListingRepository.findById(event.storeListingId()).orElse(null);
        if (item == null || listing == null) {
            return;
        }

        boolean delivered = alertDispatcher.dispatch(event);
        String status = delivered ? "SENT" : "FAILED";

        AlertNotification record = new AlertNotification(
                item,
                listing,
                event.recipientEmail(),
                event.currentPrice(),
                event.targetPrice(),
                alertDispatcher.channelName(),
                status
        );
        alertNotificationRepository.save(record);
    }

    @Transactional(readOnly = true)
    public List<AlertNotificationResponse> getUserAlerts(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found with id: " + userId);
        }

        return alertNotificationRepository.findByContainerItemContainerUserIdOrderBySentAtDesc(userId).stream()
                .map(alert -> new AlertNotificationResponse(
                        alert.getId(),
                        alert.getContainerItem().getId(),
                        alert.getStoreListing().getCanonicalProduct().getId(),
                        alert.getStoreListing().getCanonicalProduct().getCanonicalName(),
                        alert.getStoreListing().getStoreName(),
                        alert.getStoreListing().getCanonicalUrl(),
                        alert.getTriggeredPrice(),
                        alert.getTargetPrice(),
                        alert.isRead(),
                        alert.getSentAt(),
                        alert.getChannel(),
                        alert.getDeliveryStatus()
                ))
                .toList();
    }

    @Transactional
    public void markAlertAsRead(Long userId, Long alertId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found with id: " + userId);
        }

        AlertNotification alert = alertNotificationRepository
                .findByIdAndContainerItemContainerUserId(alertId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Alert " + alertId + " not found for user " + userId));

        if (!alert.isRead()) {
            alert.setRead(true);
            alertNotificationRepository.save(alert);
        }
    }

    private boolean isWithinCooldownWithoutFurtherDrop(PriceDropDetectedEvent event) {
        Optional<AlertNotification> lastAlertOpt = alertNotificationRepository
                .findTopByContainerItemIdOrderBySentAtDesc(event.containerItemId());

        if (lastAlertOpt.isEmpty()) {
            return false;
        }

        AlertNotification lastAlert = lastAlertOpt.get();
        boolean withinWindow = lastAlert.getSentAt() != null
                && lastAlert.getSentAt().isAfter(Instant.now().minus(ALERT_COOLDOWN));
        boolean notCheaperThanLastAlert = event.currentPrice().compareTo(lastAlert.getTriggeredPrice()) >= 0;

        return withinWindow && notCheaperThanLastAlert;
    }
}