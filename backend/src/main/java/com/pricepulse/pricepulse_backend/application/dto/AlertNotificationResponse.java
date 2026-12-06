package com.pricepulse.pricepulse_backend.application.dto;

import com.pricepulse.pricepulse_backend.domain.model.StoreType;

import java.math.BigDecimal;
import java.time.Instant;

public record AlertNotificationResponse(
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
) {}