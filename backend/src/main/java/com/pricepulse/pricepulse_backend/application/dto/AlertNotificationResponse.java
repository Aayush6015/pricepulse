package com.pricepulse.pricepulse_backend.application.dto;

import com.pricepulse.pricepulse_backend.domain.model.StoreType;

import java.math.BigDecimal;
import java.time.Instant;

public record AlertNotificationResponse(
        Long id,
        Long watchlistItemId,
        Long canonicalProductId,
        String canonicalName,
        StoreType storeName,
        String productUrl,
        BigDecimal triggeredPrice,
        BigDecimal targetPrice,
        boolean read,
        Instant createdAt,
        String channel,
        String deliveryStatus
) {
    public AlertNotificationResponse(
            Long alertId,
            Long containerItemId,
            Long canonicalProductId,
            String productName,
            StoreType storeName,
            String productUrl,
            BigDecimal triggeredPrice,
            BigDecimal targetPrice,
            String channel,
            String deliveryStatus,
            Instant sentAt
    ) {
        this(
                alertId,
                containerItemId,
                canonicalProductId,
                productName,
                storeName,
                productUrl,
                triggeredPrice,
                targetPrice,
                false,
                sentAt,
                channel,
                deliveryStatus
        );
    }

    public Long alertId() { return id; }
    public Long containerItemId() { return watchlistItemId; }
    public String productName() { return canonicalName; }
    public Instant sentAt() { return createdAt; }
}