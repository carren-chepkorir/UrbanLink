package com.urbanlink.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "orders")
@Data
@NoArgsConstructor
public class Order {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String customerName;
    private String phoneNumber;

    @Enumerated(EnumType.STRING)
    private ServiceType serviceType;

    @Column(columnDefinition = "TEXT")
    private String itemDescription;

    private String pickupLocation;
    private String deliveryLocation;

    private Integer quotedPriceKes;

    @Enumerated(EnumType.STRING)
    private OrderStatus status = OrderStatus.PENDING;

    private String sessionId;

    @Column(updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    private LocalDateTime updatedAt = LocalDateTime.now();

    @PreUpdate
    public void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // ── Convenience constructor called from tools ─────────────────────────────
    public Order(String customerName, String phoneNumber, ServiceType serviceType,
                 String itemDescription, String pickupLocation,
                 String deliveryLocation, Integer quotedPriceKes, String sessionId) {
        this.customerName = customerName;
        this.phoneNumber = phoneNumber;
        this.serviceType = serviceType;
        this.itemDescription = itemDescription;
        this.pickupLocation = pickupLocation;
        this.deliveryLocation = deliveryLocation;
        this.quotedPriceKes = quotedPriceKes;
        this.sessionId = sessionId;
    }

    // ── Enums ─────────────────────────────────────────────────────────────────
    public enum ServiceType {
        SINGLE_PURCHASE_CBD,
        DELIVERY_IN_CBD,
        PERSONAL_SHOPPING,
        DELIVERY_OUTSIDE_CBD,
        CONSOLIDATION
    }

    public enum OrderStatus {
        PENDING,
        CONFIRMED,
        IN_PROGRESS,
        DELIVERED,
        CANCELLED
    }
}
