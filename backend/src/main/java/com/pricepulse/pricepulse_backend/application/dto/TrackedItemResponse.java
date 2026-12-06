package com.pricepulse.pricepulse_backend.application.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record TrackedItemResponse(

    Long itemId,
    Long containerId,
    Long canonicalProductId,
    String canonicalName,
    String brand,
    String category,
    String variantFingerprint,
    BigDecimal targetPrice,
    boolean alertEnabled,
    BigDecimal lowestCurrentPrice,
    BigDecimal movingAvg90,
    Long bestListingId,
    boolean targetMet,
    List<StoreListingSummary> storeListings,
    Instant createdAt

){}
