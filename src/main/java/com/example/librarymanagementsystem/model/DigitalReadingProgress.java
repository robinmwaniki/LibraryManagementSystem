package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "digital_reading_progress", uniqueConstraints = {
        @UniqueConstraint(name = "uk_digital_progress_member_title", columnNames = {"member_id", "digital_title_id"}),
        @UniqueConstraint(name = "uk_digital_progress_user_title", columnNames = {"library_user_id", "digital_title_id"})
})
@Getter
@Setter
@NoArgsConstructor
public class DigitalReadingProgress {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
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
    private int pageNumber = 1;

    @Column(name = "location_cfi", length = 1000)
    private String locationCfi;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    @PrePersist
    @PreUpdate
    void touch() { updatedAt = LocalDateTime.now(); }
}
