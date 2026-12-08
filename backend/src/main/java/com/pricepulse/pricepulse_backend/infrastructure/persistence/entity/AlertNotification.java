package com.pricepulse.pricepulse_backend.infrastructure.persistence.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "alert_notifications")
public class AlertNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "container_item_id", nullable = false)
    private ContainerItem containerItem;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "store_listing_id", nullable = false)
    private StoreListing storeListing;

    @Column(name = "recipient_email", nullable = false, length = 255)
    private String recipientEmail;

    @Column(name = "triggered_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal triggeredPrice;

    @Column(name = "target_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal targetPrice;

    @Column(nullable = false, length = 32)
    private String channel = "LOG";

    @Column(name = "delivery_status", nullable = false, length = 32)
    private String deliveryStatus = "SENT";

    @Column(name = "is_read", nullable = false)
    private boolean read = false;

    @Column(name = "sent_at", nullable = false, updatable = false)
    private Instant sentAt;

    protected AlertNotification() {}

    public AlertNotification(
            ContainerItem containerItem,
            StoreListing storeListing,
            String recipientEmail,
            BigDecimal triggeredPrice,
            BigDecimal targetPrice,
            String channel,
            String deliveryStatus
    ) {
        this.containerItem = containerItem;
        this.storeListing = storeListing;
        this.recipientEmail = recipientEmail;
        this.triggeredPrice = triggeredPrice;
        this.targetPrice = targetPrice;
        this.channel = channel;
        this.deliveryStatus = deliveryStatus;
    }

    @PrePersist
    void onCreate() {
        if (this.sentAt == null) {
            this.sentAt = Instant.now();
        }
    }

    public Long getId() { return id; }
    public ContainerItem getContainerItem() { return containerItem; }
    public StoreListing getStoreListing() { return storeListing; }
    public String getRecipientEmail() { return recipientEmail; }
    public BigDecimal getTriggeredPrice() { return triggeredPrice; }
    public BigDecimal getTargetPrice() { return targetPrice; }
    public String getChannel() { return channel; }
    public String getDeliveryStatus() { return deliveryStatus; }
    public boolean isRead() { return read; }
    public void setRead(boolean read) { this.read = read; }
    public Instant getSentAt() { return sentAt; }
}