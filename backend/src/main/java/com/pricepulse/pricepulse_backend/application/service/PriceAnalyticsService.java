package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.ContainerItem;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.CanonicalProductRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.ContainerItemRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.PriceHistoryRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Service
public class PriceAnalyticsService {

    private static final Duration MOVING_AVERAGE_WINDOW = Duration.ofDays(90);
    private static final BigDecimal NEAR_TARGET_MULTIPLIER = new BigDecimal("1.10");

    private final PriceHistoryRepository priceHistoryRepository;
    private final CanonicalProductRepository canonicalProductRepository;
    private final StoreListingRepository storeListingRepository;
    private final ContainerItemRepository containerItemRepository;

    public PriceAnalyticsService(
            PriceHistoryRepository priceHistoryRepository,
            CanonicalProductRepository canonicalProductRepository,
            StoreListingRepository storeListingRepository,
            ContainerItemRepository containerItemRepository
    ) {
        this.priceHistoryRepository = priceHistoryRepository;
        this.canonicalProductRepository = canonicalProductRepository;
        this.storeListingRepository = storeListingRepository;
        this.containerItemRepository = containerItemRepository;
    }

    @Transactional
    public void syncWatcherCount(Long canonicalProductId) {
        CanonicalProduct hub = canonicalProductRepository.findById(canonicalProductId).orElse(null);
        if (hub == null) {
            return;
        }

        long watcherCount = containerItemRepository.countByCanonicalProductId(canonicalProductId);
        hub.setActiveWatcherCount((int) watcherCount);
        canonicalProductRepository.save(hub);

        List<StoreListing> listings = storeListingRepository.findByCanonicalProductId(canonicalProductId);
        if (watcherCount <= 0) {
            for (StoreListing listing : listings) {
                listing.setPollingTier(PollingTier.PAUSED);
                listing.setNextCheckAt(null);
            }
            storeListingRepository.saveAll(listings);
        } else {
            Instant now = Instant.now();
            List<StoreListing> pausedListings = listings.stream()
                    .filter(l -> l.getPollingTier() == PollingTier.PAUSED)
                    .toList();
            if (!pausedListings.isEmpty()) {
                for (StoreListing listing : pausedListings) {
                    listing.setPollingTier(PollingTier.STANDARD);
                    listing.setNextCheckAt(now);
                }
                storeListingRepository.saveAll(pausedListings);
            }
        }
    }

    @Transactional
    public List<ContainerItem> updateAnalyticsAndSchedule(ResolvedListingResult resolution, BigDecimal previousPrice) {
        Instant now = Instant.now();
        CanonicalProduct hub = resolution.canonicalProduct();
        StoreListing listing = resolution.storeListing();

        // 1. Recompute 90-day moving average across all snapshots for this canonical product
        BigDecimal movingAvg90 = computeMovingAverage90(hub.getId(), now);
        if (movingAvg90 != null) {
            hub.setMovingAvg90(movingAvg90);
        }

        // 2. Sync active watcher count and find any target-price hits
        long watcherCount = containerItemRepository.countByCanonicalProductId(hub.getId());
        hub.setActiveWatcherCount((int) watcherCount);
        canonicalProductRepository.save(hub);

        List<ContainerItem> alertSubscriptions = containerItemRepository
                .findByCanonicalProductIdAndAlertEnabledTrue(hub.getId());

        // 3. Assign adaptive polling tier & next check timestamp
        PollingTier nextTier = determinePollingTier(listing, hub, watcherCount, previousPrice, alertSubscriptions);
        listing.setPollingTier(nextTier);
        listing.setNextCheckAt(nextTier == PollingTier.PAUSED ? null : now.plus(nextTier.getInterval()));
        storeListingRepository.save(listing);

        // 4. Return subscriptions whose target price is currently met while in stock
        if (!listing.isInStock() || listing.getCurrentPrice() == null) {
            return List.of();
        }
        return alertSubscriptions.stream()
                .filter(item -> listing.getCurrentPrice().compareTo(item.getTargetPrice()) <= 0)
                .toList();
    }

    BigDecimal computeMovingAverage90(Long canonicalProductId, Instant now) {
        Instant cutoff = now.minus(MOVING_AVERAGE_WINDOW);
        List<BigDecimal> prices = priceHistoryRepository.findPricesByCanonicalProductIdSince(canonicalProductId, cutoff);
        if (prices.isEmpty()) {
            return null;
        }

        BigDecimal sum = prices.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(prices.size()), 2, RoundingMode.HALF_UP);
    }

    PollingTier determinePollingTier(
            StoreListing listing,
            CanonicalProduct hub,
            long watcherCount,
            BigDecimal previousPrice,
            List<ContainerItem> alertSubscriptions
    ) {
        if (watcherCount <= 0) {
            return PollingTier.PAUSED;
        }
        if (!listing.isInStock()) {
            return PollingTier.SLOW;
        }

        BigDecimal currentPrice = listing.getCurrentPrice();
        if (currentPrice == null) {
            return PollingTier.STANDARD;
        }

        // Promote to FAST if price just changed
        if (previousPrice != null && currentPrice.compareTo(previousPrice) != 0) {
            return PollingTier.FAST;
        }

        // Promote to FAST if current price is at or below the 90-day moving average
        if (hub.getMovingAvg90() != null && currentPrice.compareTo(hub.getMovingAvg90()) <= 0) {
            return PollingTier.FAST;
        }

        // Promote to FAST if current price is within 10% of any user's target price
        boolean nearAnyTarget = alertSubscriptions.stream()
                .map(ContainerItem::getTargetPrice)
                .anyMatch(target -> currentPrice.compareTo(target.multiply(NEAR_TARGET_MULTIPLIER)) <= 0);

        return nearAnyTarget ? PollingTier.FAST : PollingTier.STANDARD;
    }
}