package com.pricepulse.pricepulse_backend.application.dto;

import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;

import java.math.BigDecimal;
import java.time.Instant;

public record StoreListingSummary(
    Long listingId,
    StoreType storeName,
    String externalItemId,
    String canonicalUrl,
    BigDecimal currentPrice,
    boolean inStock,
    PollingTier pollingTier,
    Instant lastCheckedAt 
) {
}
