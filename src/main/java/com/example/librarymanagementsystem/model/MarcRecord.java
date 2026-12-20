package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "marc_records", uniqueConstraints = {
        @UniqueConstraint(name = "uk_marc_records_control_number", columnNames = "record_control_number")
})
@Getter
@Setter
@NoArgsConstructor
public class MarcRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "record_control_number", nullable = false, length = 24)
    private String recordControlNumber;

    @Column(nullable = false, length = 24)
    private String leader;

    @Lob
    @Column(name = "marc_xml", nullable = false, columnDefinition = "TEXT")
    private String marcXml;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "book_id")
    private Book book;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}