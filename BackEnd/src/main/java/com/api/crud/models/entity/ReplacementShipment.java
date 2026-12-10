package com.api.crud.models.entity;

import com.api.crud.models.enums.ReplacementShipmentStatus;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "replacement_shipments")
@Getter
@Setter
public class ReplacementShipment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, updatable = false, length = 36)
    private String reference;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_item_id", nullable = false, updatable = false)
    private OrderItem item;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReplacementShipmentStatus status;

    @Embedded
    private OrderShipmentTracking tracking;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
