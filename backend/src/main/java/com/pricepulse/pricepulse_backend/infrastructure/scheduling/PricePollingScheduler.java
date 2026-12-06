package com.pricepulse.pricepulse_backend.infrastructure.scheduling;

import com.pricepulse.pricepulse_backend.application.service.PriceAnalyticsService;
import com.pricepulse.pricepulse_backend.application.service.ProductIngestionService;
import com.pricepulse.pricepulse_backend.application.service.ResolvedListingResult;
import com.pricepulse.pricepulse_backend.domain.event.PriceDropDetectedEvent;
import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.exception.ScrapingException;
import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.ContainerItem;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Component
public class PricePollingScheduler {

    private static final Logger log = LoggerFactory.getLogger(PricePollingScheduler.class);
    private static final Duration SCRAPE_BACKOFF = Duration.ofHours(4);
    private static final Duration DOM_ERROR_BACKOFF = Duration.ofHours(12);

    private final StoreListingRepository storeListingRepository;
    private final ProductIngestionService productIngestionService;
    private final PriceAnalyticsService priceAnalyticsService;
    private final ApplicationEventPublisher eventPublisher;

    public PricePollingScheduler(
            StoreListingRepository storeListingRepository,
            ProductIngestionService productIngestionService,
            PriceAnalyticsService priceAnalyticsService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.storeListingRepository = storeListingRepository;
        this.productIngestionService = productIngestionService;
        this.priceAnalyticsService = priceAnalyticsService;
        this.eventPublisher = eventPublisher;
    }

    @Scheduled(fixedDelayString = "${pricepulse.polling.fixed-delay-ms:60000}", initialDelayString = "${pricepulse.polling.initial-delay-ms:30000}")
    public void pollDueListings() {
        Instant now = Instant.now();
        List<StoreListing> dueListings = storeListingRepository
                .findTop50ByPollingTierNotAndNextCheckAtLessThanEqualOrderByNextCheckAtAsc(PollingTier.PAUSED, now);

        if (dueListings.isEmpty()) {
            return;
        }

        List<StoreListing> interleaved = interleaveByStore(dueListings);
        log.info("Polling {} due store listings across storefronts", interleaved.size());

        for (StoreListing listing : interleaved) {
            processSingleListing(listing);
        }
    }

    void processSingleListing(StoreListing listing) {
        BigDecimal previousPrice = listing.getCurrentPrice();
        try {
            ResolvedListingResult result = productIngestionService.refreshListing(listing);
            List<ContainerItem> triggeredAlerts = priceAnalyticsService.updateAnalyticsAndSchedule(result, previousPrice);

            CanonicalProduct hub = result.canonicalProduct();
            StoreListing updatedListing = result.storeListing();
            Instant detectedAt = Instant.now();

            for (ContainerItem item : triggeredAlerts) {
                eventPublisher.publishEvent(new PriceDropDetectedEvent(
                        item.getId(),
                        updatedListing.getId(),
                        hub.getId(),
                        hub.getCanonicalName(),
                        updatedListing.getStoreName(),
                        updatedListing.getCanonicalUrl(),
                        item.getContainer().getUser().getEmail(),
                        updatedListing.getCurrentPrice(),
                        item.getTargetPrice(),
                        detectedAt
                ));
            }
        } catch (ScrapingException ex) {
            log.warn("Scraping backoff for listingId={} store={} status={}: {}",
                    listing.getId(), listing.getStoreName(), ex.getStatusCode(), ex.getMessage());
            applyBackoff(listing, SCRAPE_BACKOFF);
        } catch (DomExtractionException ex) {
            log.warn("DOM extraction backoff for listingId={} store={}: {}",
                    listing.getId(), listing.getStoreName(), ex.getMessage());
            applyBackoff(listing, DOM_ERROR_BACKOFF);
        } catch (Exception ex) {
            log.error("Unexpected polling failure for listingId={}: {}", listing.getId(), ex.getMessage(), ex);
            applyBackoff(listing, SCRAPE_BACKOFF);
        }
    }

    private void applyBackoff(StoreListing listing, Duration backoff) {
        Instant now = Instant.now();
        listing.setLastCheckedAt(now);
        listing.setPollingTier(PollingTier.SLOW);
        listing.setNextCheckAt(now.plus(backoff));
        storeListingRepository.save(listing);
    }

    List<StoreListing> interleaveByStore(List<StoreListing> listings) {
        Map<StoreType, Deque<StoreListing>> queues = new EnumMap<>(StoreType.class);
        for (StoreListing listing : listings) {
            queues.computeIfAbsent(listing.getStoreName(), ignored -> new ArrayDeque<>()).addLast(listing);
        }

        List<StoreListing> ordered = new ArrayList<>(listings.size());
        boolean added;
        do {
            added = false;
            for (Deque<StoreListing> queue : queues.values()) {
                if (!queue.isEmpty()) {
                    ordered.add(queue.removeFirst());
                    added = true;
                }
            }
        } while (added);

        return ordered;
    }
}