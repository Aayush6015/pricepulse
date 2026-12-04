package com.pricepulse.pricepulse_backend.domain.model;

import java.time.Duration;

public enum PollingTier {
    FAST(Duration.ofHours(2)),
    STANDARD(Duration.ofHours(6)),
    SLOW(Duration.ofHours(24)),
    PAUSED(Duration.ZERO);

    private final Duration interval;

    PollingTier(Duration interval) {
        this.interval = interval;
    }

    public Duration getInterval() {
        return interval;
    }
}