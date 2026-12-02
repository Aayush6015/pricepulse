package com.pricepulse.pricepulse_backend.domain.extractor;

import com.pricepulse.pricepulse_backend.domain.exception.DomExtractionException;
import com.pricepulse.pricepulse_backend.domain.model.ScrapedProductData;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DomExtractionServiceTest {

    private DomExtractionService extractionService;

    @BeforeEach
    void setUp() {
        extractionService = new DomExtractionService(List.of(
                new AmazonDomExtractor(),
                new FlipkartDomExtractor(),
                new MyntraDomExtractor(),
                new AjioDomExtractor(),
                new SouledStoreDomExtractor()
        ));
    }

    @Test
    void shouldExtractAmazonProductData() {
        String html = """
                <html><body>
                  <a id="bylineInfo">Visit the Kvetoo Store</a>
                  <span id="productTitle">Kvetoo Men's High Neck Cable Knit Sweater</span>
                  <div id="corePriceDisplay_desktop_feature_div">
                    <span class="a-price-whole">949<span class="a-price-decimal">.</span></span>
                  </div>
                  <span class="basisPrice"><span class="a-offscreen">₹3,499</span></span>
                  <div id="availability"><span>In stock</span></div>
                </body></html>
                """;

        ScrapedProductData data = extractionService.extract(StoreType.AMAZON, html);

        assertEquals("Kvetoo Men's High Neck Cable Knit Sweater", data.rawTitle());
        assertEquals(new BigDecimal("949.00"), data.currentPrice());
        assertEquals(new BigDecimal("3499.00"), data.mrp());
        assertTrue(data.inStock());
        assertEquals("Kvetoo", data.brand());
    }

    @Test
    void shouldExtractFlipkartProductData() {
        String html = """
                <html><body>
                  <h1>METRONAUT Men Regular Fit Solid Spread Collar Casual Shirt</h1>
                  <div class="v1zwn21n v1zwn20" font="default-fk-font-m">₹298</div>
                </body></html>
                """;

        ScrapedProductData data = extractionService.extract(StoreType.FLIPKART, html);

        assertEquals("METRONAUT Men Regular Fit Solid Spread Collar Casual Shirt", data.rawTitle());
        assertEquals(new BigDecimal("298.00"), data.currentPrice());
        assertEquals(new BigDecimal("298.00"), data.mrp());
        assertTrue(data.inStock());
        assertEquals("METRONAUT", data.brand());
    }

    @Test
    void shouldExtractMyntraProductData() {
        String html = """
                <html><body>
                  <h1 class="pdp-title">Louis Philippe Jeans</h1>
                  <h1 class="pdp-name">Men Slim Fit Over Dyed Soft Handfeel Full Sleeve Casual Shirt</h1>
                  <span class="pdp-price"><strong>₹1379</strong></span>
                </body></html>
                """;

        ScrapedProductData data = extractionService.extract(StoreType.MYNTRA, html);

        assertEquals("Louis Philippe Jeans Men Slim Fit Over Dyed Soft Handfeel Full Sleeve Casual Shirt", data.rawTitle());
        assertEquals(new BigDecimal("1379.00"), data.currentPrice());
        assertTrue(data.inStock());
        assertEquals("Louis Philippe Jeans", data.brand());
    }

    @Test
    void shouldExtractAjioProductData() {
        String html = """
                <html><body>
                  <h2 class="brand-name">NEONOMAD</h2>
                  <h1 class="prod-name">Men Graphic Regular Fit T-Shirt Black</h1>
                  <div class="prod-sp">₹699</div>
                  <span class="prod-cp">₹1,399</span>
                </body></html>
                """;

        ScrapedProductData data = extractionService.extract(StoreType.AJIO, html);

        assertEquals("NEONOMAD Men Graphic Regular Fit T-Shirt Black", data.rawTitle());
        assertEquals(new BigDecimal("699.00"), data.currentPrice());
        assertEquals(new BigDecimal("1399.00"), data.mrp());
        assertTrue(data.inStock());
        assertEquals("NEONOMAD", data.brand());
    }

    @Test
    void shouldExtractSouledStoreInStockAndSoldOutStates() {
        String soldOutHtml = """
                <html><body>
                  <h1 class="fbold mb-0 product-info-module__n0ltAa__titleSize">Stripe Shirt: Shadow</h1>
                  <span class="product-info-module__n0ltAa__prodCat">Men Checks And Stripes Shirts</span>
                  <div class="product-info-module__n0ltAa__splProductPrice"><span>₹</span>1299</div>
                  <span class="product-info-module__n0ltAa__strikeDiscountPrice">₹1499</span>
                  <span class="product-variant-module__V1ijmq__notifyCardLead">Currently sold out.</span>
                </body></html>
                """;

        ScrapedProductData soldOutData = extractionService.extract(StoreType.SOULED_STORE, soldOutHtml);
        assertEquals("Stripe Shirt: Shadow", soldOutData.rawTitle());
        assertEquals(new BigDecimal("1299.00"), soldOutData.currentPrice());
        assertEquals(new BigDecimal("1499.00"), soldOutData.mrp());
        assertEquals("Men Checks And Stripes Shirts", soldOutData.category());
        assertFalse(soldOutData.inStock());

        String inStockHtml = """
                <html><body>
                  <h1 class="product-info-module__n0ltAa__titleSize">Men Slim Fit Shirt: Ice Blue Stripes</h1>
                  <div class="product-info-module__n0ltAa__splProductPrice">₹1299</div>
                  <button class="product-info-module__n0ltAa__addToCartBtn">ADD TO CART</button>
                </body></html>
                """;

        ScrapedProductData inStockData = extractionService.extract(StoreType.SOULED_STORE, inStockHtml);
        assertTrue(inStockData.inStock());
    }

    @Test
    void shouldThrowExceptionWhenHtmlIsBlankOrMissingPrice() {
        assertThrows(DomExtractionException.class, () -> extractionService.extract(StoreType.AMAZON, "   "));
        assertThrows(DomExtractionException.class, () -> extractionService.extract(StoreType.AMAZON, "<html><body><span id='productTitle'>Title Only</span></body></html>"));
    }
}