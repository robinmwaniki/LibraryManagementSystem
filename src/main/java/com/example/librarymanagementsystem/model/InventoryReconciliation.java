package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * A controlled count of shelf-available copies. The snapshot records the
 * catalogue balance and outstanding allocation context at the time of count.
 */
@Entity
@Table(name = "inventory_reconciliations", indexes = {
        @Index(name = "idx_inventory_reconciliations_status_created", columnList = "status,created_at"),
        @Index(name = "idx_inventory_reconciliations_book_created", columnList = "book_id,created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class InventoryReconciliation {
    public enum Status { DRAFT, SUBMITTED, APPROVED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "book_id", nullable = false)
    private Book book;

    @Column(name = "total_at_count", nullable = false)
    private int totalAtCount;

    @Column(name = "available_at_count", nullable = false)
    private int availableAtCount;

    @Column(name = "counted_available", nullable = false)
    private int countedAvailable;

    @Column(nullable = false)
    private int variance;

    @Column(nullable = false, length = 500)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Status status = Status.DRAFT;

    @Column(name = "created_by", nullable = false, length = 120, updatable = false)
    private String createdBy;

    @Column(name = "submitted_by", length = 120)
    private String submittedBy;

    @Column(name = "reviewed_by", length = 120)
    private String reviewedBy;

    @Column(name = "review_comment", length = 500)
    private String reviewComment;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "inventory_movement_id", unique = true,
            foreignKey = @ForeignKey(name = "fk_reconciliation_movement"))
    private InventoryMovement inventoryMovement;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
