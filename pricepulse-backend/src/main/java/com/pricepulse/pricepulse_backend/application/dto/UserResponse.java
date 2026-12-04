package com.pricepulse.pricepulse_backend.application.dto;

import java.time.Instant;

public record UserResponse(
    Long id,
    String email,
    Instant createdAt
) {}
