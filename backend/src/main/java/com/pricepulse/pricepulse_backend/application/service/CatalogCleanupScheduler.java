package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.CanonicalProductRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.PriceHistoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

@Component
public class CatalogCleanupScheduler {

    private static final Logger log = LoggerFactory.getLogger(CatalogCleanupScheduler.class);
    private static final Duration DORMANT_PRODUCT_RETENTION = Duration.ofDays(90);
    private static final Duration PRICE_HISTORY_RETENTION = Duration.ofDays(365);

    private final CanonicalProductRepository canonicalProductRepository;
    private final PriceHistoryRepository priceHistoryRepository;

    public CatalogCleanupScheduler(
            CanonicalProductRepository canonicalProductRepository,
            PriceHistoryRepository priceHistoryRepository
    ) {
        this.canonicalProductRepository = canonicalProductRepository;
        this.priceHistoryRepository = priceHistoryRepository;
    }

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void purgeStaleCatalogData() {
        Instant now = Instant.now();
        int removedProducts = canonicalProductRepository.deleteDormantProductsBefore(
                now.minus(DORMANT_PRODUCT_RETENTION)
        );
        int prunedSnapshots = priceHistoryRepository.deleteSnapshotsOlderThan(
                now.minus(PRICE_HISTORY_RETENTION)
        );

        if (removedProducts > 0 || prunedSnapshots > 0) {
            log.info(
                    "Catalog cleanup completed: deleted {} dormant products (>90d) and {} old snapshots (>365d)",
                    removedProducts,
                    prunedSnapshots
            );
        }
    }
}