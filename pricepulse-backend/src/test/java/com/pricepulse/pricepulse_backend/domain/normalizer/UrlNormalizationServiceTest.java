package com.pricepulse.pricepulse_backend.domain.normalizer;

import com.pricepulse.pricepulse_backend.domain.exception.UrlNormalizationException;
import com.pricepulse.pricepulse_backend.domain.model.NormalizedLink;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UrlNormalizationServiceTest {

    private UrlNormalizationService normalizationService;

    @BeforeEach
    void setUp() {
        List<UrlNormalizerStrategy> strategies = List.of(
                new AmazonNormalizer(),
                new FlipkartNormalizer(),
                new MyntraNormalizer(),
                new AjioNormalizer(),
                new SouledStoreNormalizer()
        );

        Map<String, String> stubShortLinks = Map.of(
                "https://amzn.in/d/abc1234",
                "https://www.amazon.in/Google-Pixel-Obsidian-256GB-Storage/dp/B0HJHM98QD/ref=sr_1_5?th=1"
        );

        RedirectResolver stubResolver = url -> stubShortLinks.getOrDefault(url, url);
        normalizationService = new UrlNormalizationService(strategies, stubResolver);
    }

    @ParameterizedTest
    @CsvSource({
            "https://www.amazon.in/Google-Pixel-Obsidian-256GB-Storage/dp/B0HJHM98QD/ref=sr_1_5?crid=123&th=1, AMAZON, B0HJHM98QD, https://www.amazon.in/dp/B0HJHM98QD",
            "https://amazon.in/gp/product/b0hfx8wcnf?ie=UTF8&psc=1, AMAZON, B0HFX8WCNF, https://www.amazon.in/dp/B0HFX8WCNF",
            "https://www.flipkart.com/google-pixel-11-obsidian-256-gb/p/itm12345?pid=MOBG789XYZ&lid=LSTMOB&marketplace=FLIPKART, FLIPKART, MOBG789XYZ, https://www.flipkart.com/product/p/itme?pid=MOBG789XYZ",
            "https://www.myntra.com/shirts/snitch/snitch-men-black-slim-fit-shirt/29348840/buy, MYNTRA, 29348840, https://www.myntra.com/p/b/i/29348840/buy",
            "https://www.ajio.com/men-lace-up-sneakers/p/700872472_OLIVE?utm_source=share, AJIO, 700872472_olive, https://www.ajio.com/item/p/700872472_olive",
            "https://www.thesouledstore.com/product/tss-originals-champions-men-oversized-t-shirts?gte=1, SOULED_STORE, tss-originals-champions-men-oversized-t-shirts, https://www.thesouledstore.com/product/tss-originals-champions-men-oversized-t-shirts"
    })
    void shouldNormalizeSupportedStoreUrls(String rawUrl, StoreType expectedStore, String expectedId, String expectedCanonical) {
        NormalizedLink result = normalizationService.normalize(rawUrl);

        assertEquals(expectedStore, result.storeType());
        assertEquals(expectedId, result.externalItemId());
        assertEquals(expectedCanonical, result.canonicalUrl());
    }

    @Test
    void shouldExpandMobileShortLinkAndNormalize() {
        NormalizedLink result = normalizationService.normalize("https://amzn.in/d/abc1234");

        assertEquals(StoreType.AMAZON, result.storeType());
        assertEquals("B0HJHM98QD", result.externalItemId());
        assertEquals("https://www.amazon.in/dp/B0HJHM98QD", result.canonicalUrl());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "",
            "   ",
            "not-a-valid-url",
            "ftp://www.amazon.in/dp/B0HJHM98QD",
            "https://www.ebay.com/itm/123456",
            "https://www.amazon.in/s?k=pixel+11",
            "https://www.flipkart.com/search?q=pixel+11",
            "https://www.myntra.com/men-tshirts"
    })
    void shouldRejectInvalidOrUnsupportedUrls(String invalidUrl) {
        assertThrows(UrlNormalizationException.class, () -> normalizationService.normalize(invalidUrl));
    }
}