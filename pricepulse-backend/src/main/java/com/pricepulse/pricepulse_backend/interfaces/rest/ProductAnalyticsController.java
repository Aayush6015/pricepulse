package com.pricepulse.pricepulse_backend.interfaces.rest;

import com.pricepulse.pricepulse_backend.application.dto.PriceHistoryPointResponse;
import com.pricepulse.pricepulse_backend.application.service.WatchlistService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/products")
public class ProductAnalyticsController {
    
    private final WatchlistService watchlistService;
    public ProductAnalyticsController(WatchlistService   watchlistService){
        this.watchlistService = watchlistService;
    }

    @GetMapping("/{canonicalProductId}/history")
    public ResponseEntity<List<PriceHistoryPointResponse>> getProductHistory(
        @PathVariable Long canonicalProductId,
        @RequestParam(defaultValue = "90") int days
    ){
        return ResponseEntity.ok(watchlistService.getProductPriceHistory(canonicalProductId, days));

    }

}
