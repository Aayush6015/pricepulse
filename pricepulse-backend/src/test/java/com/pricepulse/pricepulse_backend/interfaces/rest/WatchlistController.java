package com.pricepulse.pricepulse_backend.interfaces.rest;

import com.pricepulse.pricepulse_backend.application.dto.ContainerResponse;
import com.pricepulse.pricepulse_backend.application.dto.StoreListingSummary;
import com.pricepulse.pricepulse_backend.application.dto.TrackProductRequest;
import com.pricepulse.pricepulse_backend.application.dto.TrackedItemResponse;
import com.pricepulse.pricepulse_backend.application.service.WatchlistService;
import com.pricepulse.pricepulse_backend.domain.exception.DuplicateResourceException;
import com.pricepulse.pricepulse_backend.domain.exception.ResourceNotFoundException;
import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class WatchlistControllerTest {

    @Mock
    private WatchlistService watchlistService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        WatchlistController controller = new WatchlistController(watchlistService);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void shouldCreateContainerAndReturn201() throws Exception {
        ContainerResponse response = new ContainerResponse(10L, 1L, "Sneaker Wishlist", 0, Instant.now());
        when(watchlistService.createContainer(1L, "Sneaker Wishlist")).thenReturn(response);

        mockMvc.perform(post("/api/v1/users/1/containers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Sneaker Wishlist"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.name").value("Sneaker Wishlist"));
    }

    @Test
    void shouldTrackProductAndReturn201WithStoreListings() throws Exception {
        StoreListingSummary listingSummary = new StoreListingSummary(
                500L,
                StoreType.AJIO,
                "469718519_blackwhite",
                "https://www.ajio.com/asics-men-jolt-5/p/469718519_blackwhite",
                new BigDecimal("3000.00"),
                true,
                PollingTier.FAST,
                Instant.now()
        );
        TrackedItemResponse response = new TrackedItemResponse(
                900L, 10L, 50L,
                "ASICS Men Jolt 5 Running Shoes",
                "ASICS", "Sports Shoes", "BLACK_WHITE",
                new BigDecimal("3200.00"), true,
                new BigDecimal("3000.00"), new BigDecimal("3500.00"),
                500L, true, List.of(listingSummary), Instant.now()
        );

        when(watchlistService.trackProductInContainer(eq(1L), eq(10L), any(TrackProductRequest.class)))
                .thenReturn(response);

        mockMvc.perform(post("/api/v1/users/1/containers/10/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "url": "https://www.ajio.com/asics-men-jolt-5/p/469718519_blackwhite",
                                  "targetPrice": 3200.00
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.itemId").value(900))
                .andExpect(jsonPath("$.targetMet").value(true))
                .andExpect(jsonPath("$.storeListings[0].storeName").value("AJIO"));
    }

    @Test
    void shouldReturn409ConflictWhenTrackingDuplicateProduct() throws Exception {
        when(watchlistService.trackProductInContainer(eq(1L), eq(10L), any(TrackProductRequest.class)))
                .thenThrow(new DuplicateResourceException("Product is already tracked in container"));

        mockMvc.perform(post("/api/v1/users/1/containers/10/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "url": "https://www.ajio.com/asics-men-jolt-5/p/469718519_blackwhite",
                                  "targetPrice": 3200.00
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Duplicate Resource"));
    }

    @Test
    void shouldReturn404WhenContainerDoesNotExist() throws Exception {
        when(watchlistService.getContainerItems(1L, 999L))
                .thenThrow(new ResourceNotFoundException("Container 999 not found for user 1"));

        mockMvc.perform(get("/api/v1/users/1/containers/999/items"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.title").value("Resource Not Found"));
    }

    @Test
    void shouldDeleteTrackedItemAndReturn204() throws Exception {
        doNothing().when(watchlistService).removeTrackedItem(1L, 10L, 900L);

        mockMvc.perform(delete("/api/v1/users/1/containers/10/items/900"))
                .andExpect(status().isNoContent());
    }
}