package com.pricepulse.pricepulse_backend.domain.model;

import java.math.BigDecimal;

public record ScrapedProductData(
    String rawTitle,
    BigDecimal currentPrice,
    BigDecimal mrp,
    boolean inStock,
    String brand,
    String category,
    String variantAttributes
) {}
