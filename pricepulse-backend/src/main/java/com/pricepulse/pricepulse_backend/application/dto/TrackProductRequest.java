package com.pricepulse.pricepulse_backend.application.dto;

import java.math.BigDecimal;

public record TrackProductRequest(
    String url,
    BigDecimal targetPrice
) {
} 
 
