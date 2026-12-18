package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Entity
@Table(name = "library_notifications",
        uniqueConstraints = @UniqueConstraint(name = "uk_library_notification_reminder",
                columnNames = {"borrowing_id", "reminder_type", "scheduled_date"}),
        indexes = {
                @Index(name = "idx_library_notifications_created", columnList = "created_at"),
                @Index(name = "idx_library_notifications_email_retry", columnList = "email_status,last_attempt_at"),
                @Index(name = "idx_library_notifications_sms_retry", columnList = "sms_status,sms_last_attempt_at")
        })
@Data
@NoArgsConstructor
public class LibraryNotification {
    public enum ReminderType { DUE_SOON, OVERDUE }
    public enum EmailStatus { NOT_REQUESTED, PENDING, SENT, FAILED }
    public enum SmsStatus { NOT_REQUESTED, PENDING, SENT, FAILED }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "borrowing_id", nullable = false)
    private BorrowingRecord borrowing;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(name = "reminder_type", nullable = false, length = 20)
    private ReminderType reminderType;

    @Column(name = "scheduled_date", nullable = false)
    private LocalDateTime scheduledDate;

    @Column(nullable = false, length = 500)
    private String message;

    @Column(name = "in_app_visible", nullable = false)
    private boolean inAppVisible = true;

    @Enumerated(EnumType.STRING)
    @Column(name = "email_status", nullable = false, length = 20)
    private EmailStatus emailStatus = EmailStatus.NOT_REQUESTED;

    @Column(name = "attempt_count", nullable = false)
    private int attemptCount;

    @Column(name = "last_attempt_at")
    private LocalDateTime lastAttemptAt;

    @Column(name = "email_sent_at")
    private LocalDateTime emailSentAt;

    @Column(name = "last_error", length = 1000)
    private String lastError;

    @Enumerated(EnumType.STRING)
    @Column(name = "sms_status", nullable = false, length = 20)
    private SmsStatus smsStatus = SmsStatus.NOT_REQUESTED;

    @Column(name = "sms_attempt_count", nullable = false)
    private int smsAttemptCount;

    @Column(name = "sms_last_attempt_at")
    private LocalDateTime smsLastAttemptAt;

    @Column(name = "sms_sent_at")
    private LocalDateTime smsSentAt;

    @Column(name = "sms_last_error", length = 1000)
    private String smsLastError;

    @Column(name = "read_at")
    private LocalDateTime readAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = LocalDateTime.now();
    }
}
