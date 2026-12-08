package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.application.dto.*;
import com.pricepulse.pricepulse_backend.domain.event.PriceDropDetectedEvent;
import com.pricepulse.pricepulse_backend.domain.exception.DuplicateResourceException;
import com.pricepulse.pricepulse_backend.domain.exception.ResourceNotFoundException;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.*;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;

@Service
public class WatchlistService {

    private final UserRepository userRepository;
    private final UserContainerRepository userContainerRepository;
    private final ContainerItemRepository containerItemRepository;
    private final CanonicalProductRepository canonicalProductRepository;
    private final StoreListingRepository storeListingRepository;
    private final PriceHistoryRepository priceHistoryRepository;
    private final AlertNotificationRepository alertNotificationRepository;
    private final ProductIngestionService productIngestionService;
    private final PriceAnalyticsService priceAnalyticsService;
    private final ApplicationEventPublisher eventPublisher;

    public WatchlistService(
            UserRepository userRepository,
            UserContainerRepository userContainerRepository,
            ContainerItemRepository containerItemRepository,
            CanonicalProductRepository canonicalProductRepository,
            StoreListingRepository storeListingRepository,
            PriceHistoryRepository priceHistoryRepository,
            AlertNotificationRepository alertNotificationRepository,
            ProductIngestionService productIngestionService,
            PriceAnalyticsService priceAnalyticsService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.userRepository = userRepository;
        this.userContainerRepository = userContainerRepository;
        this.containerItemRepository = containerItemRepository;
        this.canonicalProductRepository = canonicalProductRepository;
        this.storeListingRepository = storeListingRepository;
        this.priceHistoryRepository = priceHistoryRepository;
        this.alertNotificationRepository = alertNotificationRepository;
        this.productIngestionService = productIngestionService;
        this.priceAnalyticsService = priceAnalyticsService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public User getOrCreateUser(String email) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalArgumentException("A valid email address is required");
        }
        String normalizedEmail = email.trim().toLowerCase();
        User user = userRepository.findByEmail(normalizedEmail)
                .orElseGet(() -> userRepository.save(new User(normalizedEmail, "LOCAL_DEV_HASH")));

        boolean hasContainers = !userContainerRepository.findByUserIdOrderByCreatedAtDesc(user.getId()).isEmpty();
        if (!hasContainers) {
            userContainerRepository.save(new UserContainer(user, "GENERAL"));
        }

        return user;
    }

    @Transactional
    public ContainerResponse createContainer(Long userId, String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw new IllegalArgumentException("Container name must not be blank");
        }
        String name = rawName.trim();
        if (name.length() > 100) {
            throw new IllegalArgumentException("Container name must not exceed 100 characters");
        }

        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        boolean nameExists = userContainerRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .anyMatch(c -> c.getName().equalsIgnoreCase(name));
        if (nameExists) {
            throw new DuplicateResourceException("Container '" + name + "' already exists for user " + userId);
        }

        UserContainer saved = userContainerRepository.save(new UserContainer(user, name));
        return new ContainerResponse(saved.getId(), user.getId(), saved.getName(), 0, saved.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<ContainerResponse> getUserContainers(Long userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found with id: " + userId);
        }
        return userContainerRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(container -> new ContainerResponse(
                        container.getId(),
                        userId,
                        container.getName(),
                        containerItemRepository.findByContainerId(container.getId()).size(),
                        container.getCreatedAt()
                ))
                .toList();
    }

    @Transactional
    public void deleteContainer(Long userId, Long containerId) {
        UserContainer container = userContainerRepository.findByIdAndUserId(containerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Container " + containerId + " not found for user " + userId));

        if ("GENERAL".equalsIgnoreCase(container.getName())) {
            throw new IllegalArgumentException("The default 'GENERAL' container cannot be deleted");
        }

        List<ContainerItem> items = containerItemRepository.findByContainerId(container.getId());
        List<Long> itemIds = items.stream().map(ContainerItem::getId).toList();
        List<Long> affectedProductIds = items.stream()
                .map(item -> item.getCanonicalProduct().getId())
                .distinct()
                .toList();

        if (!itemIds.isEmpty()) {
            alertNotificationRepository.deleteByContainerItemIds(itemIds);
            containerItemRepository.deleteByContainerId(container.getId());
        }

        userContainerRepository.delete(container);
        userContainerRepository.flush();

        affectedProductIds.forEach(priceAnalyticsService::syncWatcherCount);
    }

    @Transactional
    public TrackedItemResponse trackProductInContainer(Long userId, Long containerId, TrackProductRequest request) {
        if (request == null || request.url() == null || request.url().isBlank()) {
            throw new IllegalArgumentException("Product URL must not be blank");
        }
        if (request.targetPrice() == null || request.targetPrice().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Target price must be greater than zero");
        }

        UserContainer container = userContainerRepository.findByIdAndUserId(containerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Container " + containerId + " not found for user " + userId));

        ResolvedListingResult resolution = productIngestionService.ingestUrl(request.url());
        CanonicalProduct hub = resolution.canonicalProduct();

        if (containerItemRepository.existsByContainerIdAndCanonicalProductId(container.getId(), hub.getId())) {
            throw new DuplicateResourceException(
                    "Product '" + hub.getCanonicalName() + "' is already tracked in container '" + container.getName() + "'");
        }

        ContainerItem savedItem = containerItemRepository.save(
                new ContainerItem(container, hub, request.targetPrice())
        );
        priceAnalyticsService.syncWatcherCount(hub.getId());

        List<ContainerItem> triggeredItems = priceAnalyticsService.updateAnalyticsAndSchedule(resolution, null);
        CanonicalProduct refreshedHub = canonicalProductRepository.findById(hub.getId()).orElse(hub);
        StoreListing listing = resolution.storeListing();

        boolean newlyAddedTriggered = triggeredItems.stream()
                .anyMatch(ci -> ci.getId().equals(savedItem.getId()));
        if (newlyAddedTriggered) {
            publishAlertForListing(savedItem, refreshedHub, listing, container.getUser().getEmail());
        }

        return buildTrackedItemResponse(savedItem, refreshedHub);
    }

    @Transactional
    public TrackedItemResponse trackProductInDefaultContainer(Long userId, TrackProductRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        UserContainer generalContainer = userContainerRepository.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .filter(c -> "GENERAL".equalsIgnoreCase(c.getName()))
                .findFirst()
                .orElseGet(() -> userContainerRepository.save(new UserContainer(user, "GENERAL")));

        return trackProductInContainer(userId, generalContainer.getId(), request);
    }

    @Transactional(readOnly = true)
    public List<TrackedItemResponse> getContainerItems(Long userId, Long containerId) {
        UserContainer container = userContainerRepository.findByIdAndUserId(containerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Container " + containerId + " not found for user " + userId));

        return containerItemRepository.findByContainerId(container.getId()).stream()
                .map(item -> buildTrackedItemResponse(item, item.getCanonicalProduct()))
                .toList();
    }

    @Transactional
    public TrackedItemResponse updateTrackedItem(Long userId, Long containerId, Long itemId, UpdateTrackedItemRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Update payload must not be null");
        }
        UserContainer container = userContainerRepository.findByIdAndUserId(containerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Container " + containerId + " not found for user " + userId));

        ContainerItem item = containerItemRepository.findById(itemId)
                .filter(ci -> ci.getContainer().getId().equals(containerId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Tracked item " + itemId + " not found in container " + containerId));

        BigDecimal previousTarget = item.getTargetPrice();
        boolean wasAlertEnabled = item.isAlertEnabled();

        if (request.targetPrice() != null) {
            if (request.targetPrice().compareTo(BigDecimal.ZERO) <= 0) {
                throw new IllegalArgumentException("Target price must be greater than zero");
            }
            item.setTargetPrice(request.targetPrice());
        }
        if (request.alertEnabled() != null) {
            item.setAlertEnabled(request.alertEnabled());
        }

        ContainerItem saved = containerItemRepository.save(item);
        CanonicalProduct hub = saved.getCanonicalProduct();

        boolean targetIncreased = request.targetPrice() != null && saved.getTargetPrice().compareTo(previousTarget) > 0;
        boolean newlyEnabled = !wasAlertEnabled && saved.isAlertEnabled();

        if (saved.isAlertEnabled() && (targetIncreased || newlyEnabled)) {
            storeListingRepository.findByCanonicalProductId(hub.getId()).stream()
                    .filter(StoreListing::isInStock)
                    .filter(l -> l.getCurrentPrice() != null && l.getCurrentPrice().compareTo(saved.getTargetPrice()) <= 0)
                    .min(Comparator.comparing(StoreListing::getCurrentPrice))
                    .ifPresent(bestListing -> publishAlertForListing(
                            saved, hub, bestListing, container.getUser().getEmail()
                    ));
        }

        return buildTrackedItemResponse(saved, hub);
    }

    @Transactional
    public void removeTrackedItem(Long userId, Long containerId, Long itemId) {
        userContainerRepository.findByIdAndUserId(containerId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Container " + containerId + " not found for user " + userId));

        ContainerItem item = containerItemRepository.findById(itemId)
                .filter(ci -> ci.getContainer().getId().equals(containerId))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Tracked item " + itemId + " not found in container " + containerId));

        Long canonicalProductId = item.getCanonicalProduct().getId();

        alertNotificationRepository.deleteByContainerItemIds(List.of(item.getId()));
        containerItemRepository.delete(item);
        containerItemRepository.flush();

        priceAnalyticsService.syncWatcherCount(canonicalProductId);
    }

    @Transactional(readOnly = true)
    public List<PriceHistoryPointResponse> getProductPriceHistory(Long canonicalProductId, int days) {
        if (!canonicalProductRepository.existsById(canonicalProductId)) {
            throw new ResourceNotFoundException("Canonical product not found with id: " + canonicalProductId);
        }
        int clampedDays = Math.max(1, Math.min(days, 365));
        Instant since = Instant.now().minus(Duration.ofDays(clampedDays));

        List<StoreListing> listings = storeListingRepository.findByCanonicalProductId(canonicalProductId);
        return listings.stream()
                .flatMap(listing -> priceHistoryRepository
                        .findByStoreListingIdAndRecordedAtAfterOrderByRecordedAtAsc(listing.getId(), since)
                        .stream()
                        .map(point -> new PriceHistoryPointResponse(
                                listing.getId(),
                                listing.getStoreName(),
                                point.getPrice(),
                                point.isInStock(),
                                point.getRecordedAt()
                        )))
                .sorted(Comparator.comparing(PriceHistoryPointResponse::recordedAt))
                .toList();
    }

    private void publishAlertForListing(
            ContainerItem item,
            CanonicalProduct hub,
            StoreListing listing,
            String recipientEmail
    ) {
        eventPublisher.publishEvent(new PriceDropDetectedEvent(
                item.getId(),
                listing.getId(),
                hub.getId(),
                hub.getCanonicalName(),
                listing.getStoreName(),
                listing.getCanonicalUrl(),
                recipientEmail,
                listing.getCurrentPrice(),
                item.getTargetPrice(),
                Instant.now()
        ));
    }

    private TrackedItemResponse buildTrackedItemResponse(ContainerItem item, CanonicalProduct hub) {
        List<StoreListingSummary> summaries = storeListingRepository.findByCanonicalProductId(hub.getId()).stream()
                .sorted(Comparator.comparing(
                        StoreListing::getCurrentPrice,
                        Comparator.nullsLast(Comparator.naturalOrder())
                ))
                .map(listing -> new StoreListingSummary(
                        listing.getId(),
                        listing.getStoreName(),
                        listing.getExternalItemId(),
                        listing.getCanonicalUrl(),
                        listing.getCurrentPrice(),
                        listing.isInStock(),
                        listing.getPollingTier(),
                        listing.getLastCheckedAt()
                ))
                .toList();

        boolean targetMet = hub.getLowestCurrentPrice() != null
                && hub.getLowestCurrentPrice().compareTo(item.getTargetPrice()) <= 0
                && summaries.stream().anyMatch(StoreListingSummary::inStock);

        return new TrackedItemResponse(
                item.getId(),
                item.getContainer().getId(),
                hub.getId(),
                hub.getCanonicalName(),
                hub.getBrand(),
                hub.getCategory(),
                hub.getVariantFingerprint(),
                item.getTargetPrice(),
                item.isAlertEnabled(),
                hub.getLowestCurrentPrice(),
                hub.getMovingAvg90(),
                hub.getBestListingId(),
                targetMet,
                summaries,
                item.getCreatedAt()
        );
    }
}