package com.example.librarymanagementsystem.model;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "digital_titles")
@Getter
@Setter
@NoArgsConstructor
public class DigitalTitle {
    public enum Format { PDF, EPUB, EXTERNAL_LINK }
    public enum RightsStatus { PUBLIC_DOMAIN, OPEN_ACCESS, LIBRARY_LICENSED, LIBRARY_OWNED, LINK_ONLY }
    public enum RightsReviewStatus { PENDING, APPROVED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id")
    private Book book;

    @JsonProperty("bookId")
    public Long getBookId() { return book == null ? null : book.getId(); }

    @Column(nullable = false, length = 255)
    private String title;

    @Column(nullable = false, length = 255)
    private String author;

    @Column(length = 3000)
    private String description;

    @Column(length = 16)
    private String language;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Format format;

    @Enumerated(EnumType.STRING)
    @Column(name = "rights_status", nullable = false, length = 24)
    private RightsStatus rightsStatus;

    @Column(name = "rights_evidence_url", nullable = false, length = 1000)
    private String rightsEvidenceUrl;

    @Enumerated(EnumType.STRING)
    @Column(name = "rights_review_status", nullable = false, length = 16)
    private RightsReviewStatus rightsReviewStatus = RightsReviewStatus.PENDING;

    @JsonIgnore
    @Column(name = "rights_reviewed_by", length = 120)
    private String rightsReviewedBy;

    @JsonIgnore
    @Column(name = "rights_reviewed_at")
    private LocalDateTime rightsReviewedAt;

    @JsonIgnore
    @Column(name = "rights_review_notes", length = 1000)
    private String rightsReviewNotes;

    @Column(name = "loan_period_days")
    private Integer loanPeriodDays;

    @Column(name = "max_concurrent_readers")
    private Integer maxConcurrentReaders;

    @Column(name = "external_url", length = 1000)
    private String externalUrl;

    @JsonIgnore
    @Column(name = "storage_key", length = 512)
    private String storageKey;

    @JsonIgnore
    @Column(name = "stored_content_type", length = 100)
    private String storedContentType;

    @JsonIgnore
    @Column(name = "stored_content_length")
    private Long storedContentLength;

    @Column(nullable = false)
    private boolean active = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        if (updatedAt == null) updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = LocalDateTime.now(); }
}