package com.pricepulse.pricepulse_backend.domain.event;

import com.pricepulse.pricepulse_backend.domain.model.StoreType;

import java.math.BigDecimal;
import java.time.Instant;

public record PriceDropDetectedEvent(
    Long containerItemId,
    Long storeListingId,
    Long canonicalProductId,
    String productName,
    StoreType storeName,
    String productUrl,
    String recipientEmail,
    BigDecimal currentPrice,
    BigDecimal targetPrice,
    Instant detectedAt
) {} 
    

