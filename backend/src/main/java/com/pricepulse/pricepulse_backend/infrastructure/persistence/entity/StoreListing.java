package com.pricepulse.pricepulse_backend.infrastructure.persistence.entity;

import com.pricepulse.pricepulse_backend.domain.model.PollingTier;
import com.pricepulse.pricepulse_backend.domain.model.StoreType;
import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity 
@Table(name = "store_listings")
public class StoreListing {
    
    @Id 
    @GeneratedValue(strategy =  GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "canonical_product_id",nullable = false)
    private CanonicalProduct canonicalProduct;

    @Enumerated(EnumType.STRING)
    @Column(name = "store_name",nullable = false,length = 32)
    private StoreType storeName;

    @Column(name = "external_item_id",nullable = false,length = 128)
    private String externalItemId;

    @Column(name = "canonical_url",nullable = false,length = 512)
    private String canonicalUrl;

    @Column(name = "current_price",precision = 10,scale = 2)
    private BigDecimal currentPrice;

    @Column(name = "in_stock",nullable = false)
    private boolean inStock = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "polling_tier",nullable = false,length =64)
    private PollingTier pollingTier = PollingTier.FAST;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "next_check_at")
    private Instant nextCheckAt;

    @Column(name = "created_at",nullable = false,updatable =  false)
    private Instant createdAt;

    protected StoreListing(){}

    public StoreListing(CanonicalProduct canonicalProduct, StoreType storeName, String externalItemId, String canonicalUrl){
        this.canonicalProduct = canonicalProduct;
        this.storeName = storeName;
        this.externalItemId = externalItemId;
        this.canonicalUrl = canonicalUrl;
    }

    @PrePersist 
    void onCreate(){
        if(this.createdAt == null){
            this.createdAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public CanonicalProduct getCanonicalProduct() { return canonicalProduct; }
    public void setCanonicalProduct(CanonicalProduct canonicalProduct) { this.canonicalProduct = canonicalProduct; }
    public StoreType getStoreName() { return storeName; }
    public void setStoreName(StoreType storeName) { this.storeName = storeName; }
    public String getExternalItemId() { return externalItemId; }
    public void setExternalItemId(String externalItemId) { this.externalItemId = externalItemId; }
    public String getCanonicalUrl() { return canonicalUrl; }
    public void setCanonicalUrl(String canonicalUrl) { this.canonicalUrl = canonicalUrl; }
    public BigDecimal getCurrentPrice() { return currentPrice; }
    public void setCurrentPrice(BigDecimal currentPrice) { this.currentPrice = currentPrice; }
    public boolean isInStock() { return inStock; }
    public void setInStock(boolean inStock) { this.inStock = inStock; }
    public PollingTier getPollingTier() { return pollingTier; }
    public void setPollingTier(PollingTier pollingTier) { this.pollingTier = pollingTier; }
    public Instant getLastCheckedAt() { return lastCheckedAt; }
    public void setLastCheckedAt(Instant lastCheckedAt) { this.lastCheckedAt = lastCheckedAt; }
    public Instant getNextCheckAt() { return nextCheckAt; }
    public void setNextCheckAt(Instant nextCheckAt) { this.nextCheckAt = nextCheckAt; }
    public Instant getCreatedAt() { return createdAt; }

}
