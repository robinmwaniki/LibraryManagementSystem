package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "books")
@Data
@NoArgsConstructor
public class Book {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private String author;

    @Column(unique = true)
    private String isbn;

    private String publisher;

    @Column(name = "publication_year")
    private Integer publicationYear;

    private String category;

    @Column(name = "total_copies", nullable = false)
    private Integer totalCopies;

    @Column(name = "available_copies", nullable = false)
    private Integer availableCopies;

    @Column(name = "shelf_location")
    private String shelfLocation;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;


    /**
     * Cover lookup is derived only from the book's ISBN and the fixed Open Library
     * Covers host. No user-supplied remote image URL is ever rendered.
     */
    @Transient
    public String getCoverImageUrl() {
        if (isbn == null || isbn.isBlank()) return null;
        String normalized = isbn.replaceAll("[^0-9Xx]", "").toUpperCase(java.util.Locale.ROOT);
        if (!normalized.matches("(?:\\d{13}|\\d{9}[0-9X])")) return null;
        return "https://covers.openlibrary.org/b/isbn/" + normalized + "-M.jpg?default=false";
    }

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
        if (this.availableCopies == null) {
            this.availableCopies = this.totalCopies;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }
}
