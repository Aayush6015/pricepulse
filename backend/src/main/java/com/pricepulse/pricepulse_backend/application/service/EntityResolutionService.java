package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.PriceHistory;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.CanonicalProductRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.PriceHistoryRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class EntityResolutionService {

    private static final double MATCH_THRESHOLD = 0.65;
    private static final Duration INITIAL_POLL_INTERVAL = Duration.ofSeconds(100);

    private static final Set<String> STOP_WORDS = Set.of(
            "men", "mens", "women", "womens", "unisex", "for", "with", "and", "the",
            "stylish", "casual", "regular", "slim", "fit", "solid", "printed",
            "full", "half", "sleeve", "sleeves", "new", "latest", "5g", "4g"
    );

    private final CanonicalProductRepository canonicalProductRepository;
    private final StoreListingRepository storeListingRepository;
    private final PriceHistoryRepository priceHistoryRepository;

    public EntityResolutionService(
            CanonicalProductRepository canonicalProductRepository,
            StoreListingRepository storeListingRepository,
            PriceHistoryRepository priceHistoryRepository
    ) {
        this.canonicalProductRepository = canonicalProductRepository;
        this.storeListingRepository = storeListingRepository;
        this.priceHistoryRepository = priceHistoryRepository;
    }

    @Transactional
    public ResolvedListingResult resolveAndPersist(NormalizedLink link, ScrapedProductData scraped) {
        Instant now = Instant.now();

        // 1. Fast-path: exact (store_name, external_item_id) already exists
        Optional<StoreListing> existingOpt = storeListingRepository
                .findByStoreNameAndExternalItemId(link.storeType(), link.externalItemId());

        if (existingOpt.isPresent()) {
            StoreListing existingListing = existingOpt.get();
            existingListing.setCanonicalUrl(link.canonicalUrl());
            existingListing.setCurrentPrice(scraped.currentPrice());
            existingListing.setInStock(scraped.inStock());
            existingListing.setLastCheckedAt(now);
            existingListing.setNextCheckAt(now.plus(INITIAL_POLL_INTERVAL));

            StoreListing savedListing = storeListingRepository.save(existingListing);
            priceHistoryRepository.save(new PriceHistory(savedListing, scraped.currentPrice(), scraped.inStock()));

            CanonicalProduct hub = savedListing.getCanonicalProduct();
            recalculateHubBestOffer(hub);
            CanonicalProduct savedHub = canonicalProductRepository.save(hub);

            return new ResolvedListingResult(savedHub, savedListing, false, true);
        }

        // 2. New store listing: find matching CanonicalProduct hub or create a new one
        Optional<CanonicalProduct> matchedHubOpt = findMatchingCanonicalProduct(scraped);
        boolean matchedExistingHub = matchedHubOpt.isPresent();

        CanonicalProduct hub = matchedHubOpt.orElseGet(() -> {
            String cleanName = buildCanonicalName(scraped.rawTitle());
            String brand = normalizeBrand(scraped.brand());
            String category = (scraped.category() == null || scraped.category().isBlank()) ? "General" : scraped.category().trim();
            String variant = normalizeVariant(scraped.variantAttributes());
            return canonicalProductRepository.save(new CanonicalProduct(cleanName, category, brand, variant));
        });

        // 3. Create StoreListing, record initial PriceHistory, and update hub best price
        StoreListing newListing = new StoreListing(hub, link.storeType(), link.externalItemId(), link.canonicalUrl());
        newListing.setCurrentPrice(scraped.currentPrice());
        newListing.setInStock(scraped.inStock());
        newListing.setPollingTier(PollingTier.FAST);
        newListing.setLastCheckedAt(now);
        newListing.setNextCheckAt(now.plus(INITIAL_POLL_INTERVAL));

        StoreListing savedListing = storeListingRepository.save(newListing);
        priceHistoryRepository.save(new PriceHistory(savedListing, scraped.currentPrice(), scraped.inStock()));

        recalculateHubBestOffer(hub);
        CanonicalProduct savedHub = canonicalProductRepository.save(hub);

        return new ResolvedListingResult(savedHub, savedListing, true, matchedExistingHub);
    }

    private Optional<CanonicalProduct> findMatchingCanonicalProduct(ScrapedProductData scraped) {
        String incomingBrand = normalizeBrand(scraped.brand());
        String incomingVariant = normalizeVariant(scraped.variantAttributes());
        Set<String> incomingTokens = tokenizeTitle(scraped.rawTitle());

        if (incomingTokens.isEmpty()) {
            return Optional.empty();
        }

        List<CanonicalProduct> candidates = !"Unknown".equalsIgnoreCase(incomingBrand)
                ? canonicalProductRepository.findByBrandIgnoreCase(incomingBrand)
                : canonicalProductRepository.findByCategoryIgnoreCase(scraped.category());

        CanonicalProduct bestCandidate = null;
        double bestScore = 0.0;

        for (CanonicalProduct candidate : candidates) {
            if (!isBrandCompatible(incomingBrand, candidate.getBrand())) {
                continue;
            }
            if (!isVariantCompatible(incomingVariant, candidate.getVariantFingerprint())) {
                continue;
            }

            Set<String> candidateTokens = tokenizeTitle(candidate.getCanonicalName());
            double score = computeSimilarity(incomingTokens, candidateTokens);

            if (score >= MATCH_THRESHOLD && score > bestScore) {
                bestScore = score;
                bestCandidate = candidate;
            }
        }

        return Optional.ofNullable(bestCandidate);
    }

    private void recalculateHubBestOffer(CanonicalProduct hub) {
        List<StoreListing> listings = storeListingRepository.findByCanonicalProductId(hub.getId());
        if (listings.isEmpty()) {
            return;
        }

        StoreListing best = listings.stream()
                .filter(l -> l.getCurrentPrice() != null && l.isInStock())
                .min(Comparator.comparing(StoreListing::getCurrentPrice))
                .orElseGet(() -> listings.stream()
                        .filter(l -> l.getCurrentPrice() != null)
                        .min(Comparator.comparing(StoreListing::getCurrentPrice))
                        .orElse(null));

        if (best != null) {
            hub.setLowestCurrentPrice(best.getCurrentPrice());
            hub.setBestListingId(best.getId());
        }
    }

    private boolean isBrandCompatible(String incomingBrand, String candidateBrand) {
        if ("Unknown".equalsIgnoreCase(incomingBrand) || candidateBrand == null || "Unknown".equalsIgnoreCase(candidateBrand)) {
            return true;
        }
        return incomingBrand.equalsIgnoreCase(candidateBrand.trim());
    }

    private boolean isVariantCompatible(String incomingVariant, String candidateVariant) {
        if (incomingVariant.isEmpty() || candidateVariant == null || candidateVariant.isBlank()) {
            return true;
        }
        return incomingVariant.equalsIgnoreCase(candidateVariant.trim());
    }

    double computeSimilarity(Set<String> tokensA, Set<String> tokensB) {
        if (tokensA.isEmpty() || tokensB.isEmpty()) {
            return 0.0;
        }
        long intersection = tokensA.stream().filter(tokensB::contains).count();
        long union = tokensA.size() + tokensB.size() - intersection;
        double jaccard = (double) intersection / union;
        double overlap = (double) intersection / Math.min(tokensA.size(), tokensB.size());
        return (0.6 * jaccard) + (0.4 * overlap);
    }

    Set<String> tokenizeTitle(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) {
            return Set.of();
        }
        String cleaned = rawTitle.toLowerCase(Locale.ROOT)
                .replaceAll("\\([^)]*\\)", " ")
                .replaceAll("[^a-z0-9\\s]", " ");

        Set<String> tokens = new LinkedHashSet<>();
        for (String token : cleaned.split("\\s+")) {
            if (token.length() >= 2 && !STOP_WORDS.contains(token)) {
                tokens.add(token);
            }
        }
        return tokens;
    }

    String buildCanonicalName(String rawTitle) {
        if (rawTitle == null || rawTitle.isBlank()) {
            return "Unnamed Product";
        }
        String primarySegment = rawTitle.split("\\|")[0].trim();
        return primarySegment.length() > 255 ? primarySegment.substring(0, 255) : primarySegment;
    }

    private String normalizeBrand(String brand) {
        return (brand == null || brand.isBlank()) ? "Unknown" : brand.trim();
    }

    private String normalizeVariant(String variant) {
        return (variant == null || variant.isBlank()) ? "" : variant.trim().toUpperCase(Locale.ROOT);
    }
}