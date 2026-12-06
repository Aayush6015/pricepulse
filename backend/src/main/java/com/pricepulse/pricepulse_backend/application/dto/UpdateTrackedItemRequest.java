package com.pricepulse.pricepulse_backend.application.dto;

import java.math.BigDecimal;

public record UpdateTrackedItemRequest(
    BigDecimal targetPrice,
    Boolean alertEnabled
) {
} 
    



