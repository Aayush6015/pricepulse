package com.pricepulse.pricepulse_backend.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "price_history")
public class PriceHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_listing_id", nullable = false)
    private StoreListing storeListing;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "in_stock", nullable = false)
    private boolean inStock = true;

    @Column(name = "recorded_at", nullable = false, updatable = false)
    private Instant recordedAt;

    protected PriceHistory() {}

    public PriceHistory(StoreListing storeListing, BigDecimal price, boolean inStock) {
        this.storeListing = storeListing;
        this.price = price;
        this.inStock = inStock;
    }

    @PrePersist
    void onCreate() {
        if (this.recordedAt == null) {
            this.recordedAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public StoreListing getStoreListing() { return storeListing; }
    public void setStoreListing(StoreListing storeListing) { this.storeListing = storeListing; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public boolean isInStock() { return inStock; }
    public void setInStock(boolean inStock) { this.inStock = inStock; }
    public Instant getRecordedAt() { return recordedAt; }
}