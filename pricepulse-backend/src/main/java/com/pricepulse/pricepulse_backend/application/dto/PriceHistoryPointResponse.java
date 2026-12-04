package com.pricepulse.pricepulse_backend.application.dto;

import com.pricepulse.pricepulse_backend.domain.model.StoreType;

import java.math.BigDecimal;
import java.time.Instant;

public record PriceHistoryPointResponse(
    Long storeListingId,
    StoreType storeName,
    BigDecimal price,
    boolean inStock,
    Instant recordedAt
) {}