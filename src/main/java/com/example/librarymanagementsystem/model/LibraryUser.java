package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name = "library_users", uniqueConstraints = @UniqueConstraint(name = "uk_library_users_username", columnNames = "username"))
@Getter @Setter @NoArgsConstructor
public class LibraryUser {
    public enum Role { ADMIN, LIBRARIAN, MEMBER }
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, length = 80, unique = true)
    private String username;
    @Column(nullable = false, length = 100)
    private String password;
    @Column(unique = true, length = 254)
    private String email;
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = true;
    @Column(name = "google_subject", unique = true, length = 255)
    private String googleSubject;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role = Role.LIBRARIAN;
    @Column(nullable = false)
    private boolean enabled = true;
    @OneToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "member_id", unique = true, foreignKey = @ForeignKey(name = "fk_library_users_member"))
    private Member member;
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
    @PrePersist void onCreate() { LocalDateTime now=LocalDateTime.now(); createdAt=now; updatedAt=now; }
    @PreUpdate void onUpdate() { updatedAt=LocalDateTime.now(); }
}