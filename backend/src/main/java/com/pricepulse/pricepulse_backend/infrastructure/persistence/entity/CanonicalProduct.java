package com.pricepulse.pricepulse_backend.infrastructure.persistence.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcType;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.time.Instant;

@Entity 
@Table(name = "canonical_products")
public class CanonicalProduct {
    
    @Id 
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "canonical_name", nullable = false, length = 255)
    private String canonicalName;

    @Column(nullable = false,length = 64)
    private String category;

    @Column(length= 100)
    private String brand;

    @Column(name = "variant_fingerprint", length = 255)
    private String variantFingerprint;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "title_embedding", columnDefinition = "json")
    private String titleEmbedding;

    @Column(name = "lowest_current_price",precision = 10,scale = 2)
    private BigDecimal lowestCurrentPrice;

    @Column(name = "best_listing_id")
    private Long bestListingId;

    @Column(name = "moving_avg_90", precision = 10,scale = 2)
    private BigDecimal movingAvg90;

    @Column(name = "active_watcher_count",nullable = false)
    private int activeWatcherCount = 0;

    @Column(name = "created_at",nullable = false, updatable = false)
    private Instant createdAt;

    @org.hibernate.annotations.UpdateTimestamp 
    @Column(name = "updated_at",nullable = false)
    private Instant updatedAt;

    protected CanonicalProduct(){}

    public CanonicalProduct(String canonicalName, String category, String brand, String variantFingerprint){
        this.canonicalName = canonicalName;
        this.category = category;
        this.brand = brand;
        this.variantFingerprint = variantFingerprint;
    }

    @PrePersist 
    void onCreate(){
        Instant now = Instant.now();
        if(this.createdAt == null) { this.createdAt = now;}
        if(this.updatedAt == null) { this.updatedAt = now;}
    }

    @PreUpdate 
    void onUpdate(){
        this.updatedAt = Instant.now();
    }

    public Long getId(){return id;}
    public String getCanonicalName(){return canonicalName;}
    public void setCanonicalName(String canonicalName){this.canonicalName = canonicalName;}
    public String getCategory(){return category;}
    public void setCategory(String category){this.category = category;}
    public String getBrand(){ return brand; }
    public void setBrand(String brand){this.brand =  brand;}
    public String getVariantFingerprint(){ return variantFingerprint;}
    public void setVariantFingerprint(String variantFingerprint){this.variantFingerprint = variantFingerprint;}
    public String getTtileEmbedding(){return titleEmbedding;}
    public void setTitleEmbedding(String titleEmbedding){this.titleEmbedding = titleEmbedding;}
    public BigDecimal getLowestCurrentPrice(){ return lowestCurrentPrice;}
    public void setLowestCurrentPrice(BigDecimal lowestCurrentPrice){this.lowestCurrentPrice = lowestCurrentPrice;}
    public Long getBestListingId(){ return bestListingId;}
    public void setBestListingId(Long bestListingId){ this.bestListingId = bestListingId;}
    public BigDecimal getMovingAvg90(){ return movingAvg90; }
    public void setMovingAvg90(BigDecimal movingAvg90){ this.movingAvg90 = movingAvg90;}
    public int getActiveWatcherCount(){return activeWatcherCount;}
    public void setActiveWatcherCount(int activeWatcherCount){this.activeWatcherCount = activeWatcherCount;}
    public Instant getCreatedAt(){return createdAt;}
    public Instant getUpdatedAt(){return updatedAt;}

}
