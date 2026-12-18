package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "inventory_movements",
        indexes = @Index(name = "idx_inventory_movements_book_time", columnList = "book_id,occurred_at"))
@Data
@NoArgsConstructor
public class InventoryMovement {
    public enum Reason { PURCHASE, DONATION, FOUND, LOST, DAMAGED, CORRECTION }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(name = "quantity_delta", nullable = false)
    private int quantityDelta;

    @Column(name = "total_before", nullable = false)
    private int totalBefore;

    @Column(name = "total_after", nullable = false)
    private int totalAfter;

    @Column(name = "available_before", nullable = false)
    private int availableBefore;

    @Column(name = "available_after", nullable = false)
    private int availableAfter;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Reason reason;

    @Column(nullable = false, length = 120)
    private String actor;

    @Column(length = 500)
    private String reference;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    @PrePersist
    void onCreate() {
        if (occurredAt == null) occurredAt = LocalDateTime.now();
    }
}
