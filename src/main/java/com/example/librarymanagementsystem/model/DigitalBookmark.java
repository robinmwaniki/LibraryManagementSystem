package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "digital_bookmarks", indexes = {@Index(name = "idx_digital_bookmarks_member_title", columnList = "member_id,digital_title_id"), @Index(name = "idx_digital_bookmarks_user_title", columnList = "library_user_id,digital_title_id")})
@Getter @Setter @NoArgsConstructor
public class DigitalBookmark {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "member_id")
    private Member member;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "library_user_id")
    private LibraryUser libraryUser;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "digital_title_id", nullable = false)
    private DigitalTitle digitalTitle;
    @Column(name = "page_number", nullable = false)
    private int pageNumber;
    @Column(name = "location_cfi", length = 1000)
    private String locationCfi;
    @Column(length = 120)
    private String label;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @PrePersist void onCreate() { createdAt = LocalDateTime.now(); }
}