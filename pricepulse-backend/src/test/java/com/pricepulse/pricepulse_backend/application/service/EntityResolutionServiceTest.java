package com.pricepulse.pricepulse_backend.application.service;

import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.CanonicalProduct;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.PriceHistory;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.entity.StoreListing;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.CanonicalProductRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.PriceHistoryRepository;
import com.pricepulse.pricepulse_backend.infrastructure.persistence.repository.StoreListingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EntityResolutionServiceTest {

    @Mock
    private CanonicalProductRepository canonicalProductRepository;

    @Mock
    private StoreListingRepository storeListingRepository;

    @Mock
    private PriceHistoryRepository priceHistoryRepository;

    private EntityResolutionService resolutionService;

    @BeforeEach
    void setUp() {
        resolutionService = new EntityResolutionService(
                canonicalProductRepository,
                storeListingRepository,
                priceHistoryRepository
        );
    }

    @Test
    void shouldMergeMatchingProductAcrossAmazonAndFlipkartIntoOneHub() {
        CanonicalProduct existingHub = new CanonicalProduct(
                "Google Pixel 11 (Obsidian, 256 GB)",
                "Mobiles",
                "Google",
                "OBSIDIAN_256GB"
        );
        ReflectionTestUtils.setField(existingHub, "id", 10L);
        existingHub.setLowestCurrentPrice(new BigDecimal("89999.00"));
        existingHub.setBestListingId(101L);

        StoreListing flipkartListing = new StoreListing(
                existingHub,
                StoreType.FLIPKART,
                "MOBPIXEL11OBS256",
                "https://www.flipkart.com/google-pixel-11/p/MOBPIXEL11OBS256"
        );
        ReflectionTestUtils.setField(flipkartListing, "id", 101L);
        flipkartListing.setCurrentPrice(new BigDecimal("89999.00"));
        flipkartListing.setInStock(true);

        NormalizedLink amazonLink = new NormalizedLink(
                StoreType.AMAZON,
                "B0PIXEL11X",
                "https://www.amazon.in/dp/B0PIXEL11X"
        );
        ScrapedProductData amazonData = new ScrapedProductData(
                "Google Pixel 11 5G (Obsidian, 256GB)",
                new BigDecimal("86499.00"),
                new BigDecimal("94999.00"),
                true,
                "Google",
                "Smartphones",
                "OBSIDIAN_256GB"
        );

        when(storeListingRepository.findByStoreNameAndExternalItemId(StoreType.AMAZON, "B0PIXEL11X"))
                .thenReturn(Optional.empty());
        when(canonicalProductRepository.findByBrandIgnoreCase("Google"))
                .thenReturn(List.of(existingHub));
        when(storeListingRepository.save(any(StoreListing.class))).thenAnswer(invocation -> {
            StoreListing saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 102L);
            return saved;
        });
        when(storeListingRepository.findByCanonicalProductId(10L))
                .thenReturn(List.of(flipkartListing, buildSavedAmazonListing(existingHub)));
        when(canonicalProductRepository.save(any(CanonicalProduct.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ResolvedListingResult result = resolutionService.resolveAndPersist(amazonLink, amazonData);

        assertTrue(result.newlyCreatedListing());
        assertTrue(result.matchedExistingCanonicalProduct());
        assertEquals(10L, result.canonicalProduct().getId());
        assertEquals(new BigDecimal("86499.00"), result.canonicalProduct().getLowestCurrentPrice());
        assertEquals(102L, result.canonicalProduct().getBestListingId());
        verify(priceHistoryRepository).save(any(PriceHistory.class));
    }

    @Test
    void shouldKeepDifferentStorageVariantsInSeparateCanonicalHubs() {
        CanonicalProduct hub256 = new CanonicalProduct(
                "Google Pixel 11 (Obsidian, 256 GB)",
                "Mobiles",
                "Google",
                "OBSIDIAN_256GB"
        );
        ReflectionTestUtils.setField(hub256, "id", 10L);

        NormalizedLink link128 = new NormalizedLink(
                StoreType.AMAZON,
                "B0PIXEL128",
                "https://www.amazon.in/dp/B0PIXEL128"
        );
        ScrapedProductData data128 = new ScrapedProductData(
                "Google Pixel 11 5G (Obsidian, 128GB)",
                new BigDecimal("79999.00"),
                new BigDecimal("84999.00"),
                true,
                "Google",
                "Mobiles",
                "OBSIDIAN_128GB"
        );

        when(storeListingRepository.findByStoreNameAndExternalItemId(StoreType.AMAZON, "B0PIXEL128"))
                .thenReturn(Optional.empty());
        when(canonicalProductRepository.findByBrandIgnoreCase("Google"))
                .thenReturn(List.of(hub256));
        when(canonicalProductRepository.save(any(CanonicalProduct.class))).thenAnswer(invocation -> {
            CanonicalProduct saved = invocation.getArgument(0);
            if (saved.getId() == null) {
                ReflectionTestUtils.setField(saved, "id", 11L);
            }
            return saved;
        });
        when(storeListingRepository.save(any(StoreListing.class))).thenAnswer(invocation -> {
            StoreListing saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 201L);
            return saved;
        });
        when(storeListingRepository.findByCanonicalProductId(11L)).thenReturn(List.of());

        ResolvedListingResult result = resolutionService.resolveAndPersist(link128, data128);

        assertTrue(result.newlyCreatedListing());
        assertFalse(result.matchedExistingCanonicalProduct());
        assertEquals(11L, result.canonicalProduct().getId());
    }

    @Test
    void shouldUpdateExistingStoreListingWithoutCreatingDuplicates() {
        CanonicalProduct hub = new CanonicalProduct("Stripe Shirt: Shadow", "Apparel", "The Souled Store", "");
        ReflectionTestUtils.setField(hub, "id", 20L);

        StoreListing existingListing = new StoreListing(
                hub,
                StoreType.SOULED_STORE,
                "utility-shirt-shadow-men",
                "https://www.thesouledstore.com/product/utility-shirt-shadow-men"
        );
        ReflectionTestUtils.setField(existingListing, "id", 301L);
        existingListing.setCurrentPrice(new BigDecimal("1499.00"));

        NormalizedLink link = new NormalizedLink(
                StoreType.SOULED_STORE,
                "utility-shirt-shadow-men",
                "https://www.thesouledstore.com/product/utility-shirt-shadow-men"
        );
        ScrapedProductData refreshedData = new ScrapedProductData(
                "Stripe Shirt: Shadow",
                new BigDecimal("1299.00"),
                new BigDecimal("1499.00"),
                true,
                "The Souled Store",
                "Apparel",
                ""
        );

        when(storeListingRepository.findByStoreNameAndExternalItemId(StoreType.SOULED_STORE, "utility-shirt-shadow-men"))
                .thenReturn(Optional.of(existingListing));
        when(storeListingRepository.save(any(StoreListing.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(storeListingRepository.findByCanonicalProductId(20L)).thenReturn(List.of(existingListing));
        when(canonicalProductRepository.save(any(CanonicalProduct.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ResolvedListingResult result = resolutionService.resolveAndPersist(link, refreshedData);

        assertFalse(result.newlyCreatedListing());
        assertTrue(result.matchedExistingCanonicalProduct());
        assertEquals(new BigDecimal("1299.00"), result.storeListing().getCurrentPrice());
        assertEquals(new BigDecimal("1299.00"), result.canonicalProduct().getLowestCurrentPrice());
        verify(priceHistoryRepository).save(any(PriceHistory.class));
    }

    private StoreListing buildSavedAmazonListing(CanonicalProduct hub) {
        StoreListing listing = new StoreListing(hub, StoreType.AMAZON, "B0PIXEL11X", "https://www.amazon.in/dp/B0PIXEL11X");
        ReflectionTestUtils.setField(listing, "id", 102L);
        listing.setCurrentPrice(new BigDecimal("86499.00"));
        listing.setInStock(true);
        return listing;
    }
}