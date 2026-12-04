package com.pricepulse.pricepulse_backend.application.dto;

import java.time.Instant;

public record ContainerResponse(
    Long id,
    Long userId,
    String name,
    int itemCount,
    Instant createdAt
) {
}
