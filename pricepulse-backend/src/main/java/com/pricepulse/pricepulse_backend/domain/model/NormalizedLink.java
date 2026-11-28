package com.pricepulse.pricepulse_backend.domain.model;

public record NormalizedLink (
    StoreType storeType,
    String externalItemId,
    String canonicalUrl
) {}
