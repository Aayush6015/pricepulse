package com.pricepulse.pricepulse_backend.interfaces.rest;

import com.pricepulse.pricepulse_backend.application.dto.*;
import com.pricepulse.pricepulse_backend.application.service.WatchlistService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users/{userId}/containers")
public class WatchlistController {

    private final WatchlistService watchlistService;

    public WatchlistController(WatchlistService watchlistService) {
        this.watchlistService = watchlistService;
    }

    @PostMapping
    public ResponseEntity<ContainerResponse> createContainer(
            @PathVariable Long userId,
            @RequestBody CreateContainerRequest request) {
        String name = request != null ? request.name() : null;
        ContainerResponse created = watchlistService.createContainer(userId, name);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    public ResponseEntity<List<ContainerResponse>> getContainers(@PathVariable Long userId) {
        return ResponseEntity.ok(watchlistService.getUserContainers(userId));
    }

    @PostMapping("/{containerId}/items")
    public ResponseEntity<TrackedItemResponse> trackProduct(
            @PathVariable Long userId,
            @PathVariable Long containerId,
            @RequestBody TrackProductRequest request) {
        TrackedItemResponse tracked = watchlistService.trackProductInContainer(userId, containerId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(tracked);
    }

    @PostMapping("/default/items")
    public ResponseEntity<TrackedItemResponse> trackProductInDefaultContainer(
            @PathVariable Long userId,
            @RequestBody TrackProductRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(watchlistService.trackProductInDefaultContainer(userId, request));
    }

    @GetMapping("/{containerId}/items")
    public ResponseEntity<List<TrackedItemResponse>> getContainerItems(
            @PathVariable Long userId,
            @PathVariable Long containerId) {
        return ResponseEntity.ok(watchlistService.getContainerItems(userId, containerId));
    }

    @PatchMapping("/{containerId}/items/{itemId}")
    public ResponseEntity<TrackedItemResponse> updateTrackedItem(
            @PathVariable Long userId,
            @PathVariable Long containerId,
            @PathVariable Long itemId,
            @RequestBody UpdateTrackedItemRequest request) {
        return ResponseEntity.ok(watchlistService.updateTrackedItem(userId, containerId, itemId, request));
    }

    @DeleteMapping("/{containerId}")
    public ResponseEntity<Void> deleteContainer(
            @PathVariable Long userId,
            @PathVariable Long containerId) {
        watchlistService.deleteContainer(userId, containerId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{containerId}/items/{itemId}")
    public ResponseEntity<Void> removeTrackedItem(
            @PathVariable Long userId,
            @PathVariable Long containerId,
            @PathVariable Long itemId) {
        watchlistService.removeTrackedItem(userId, containerId, itemId);
        return ResponseEntity.noContent().build();
    }
}