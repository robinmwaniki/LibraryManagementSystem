package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.LibraryNotification;
import com.example.librarymanagementsystem.model.LibraryNotification.EmailStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;

public interface LibraryNotificationRepository extends JpaRepository<LibraryNotification, Long> {
    boolean existsByBorrowingIdAndReminderTypeAndScheduledDate(
            Long borrowingId, LibraryNotification.ReminderType reminderType, LocalDateTime scheduledDate);

    @Query("""
        SELECT n FROM LibraryNotification n
        JOIN FETCH n.borrowing b
        JOIN FETCH b.book
        JOIN FETCH n.member
        ORDER BY n.createdAt DESC, n.id DESC
        """)
    Page<LibraryNotification> findVisibleNotifications(Pageable pageable);

    long countByInAppVisibleTrueAndReadAtIsNull();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT n FROM LibraryNotification n
        JOIN FETCH n.borrowing b
        JOIN FETCH b.book
        JOIN FETCH n.member
        WHERE n.emailStatus IN :statuses
          AND (n.lastAttemptAt IS NULL OR n.lastAttemptAt <= :retryBefore)
          AND n.attemptCount < :maxAttempts
        ORDER BY n.createdAt ASC, n.id ASC
        """)
    java.util.List<LibraryNotification> findEmailRetries(
            @Param("statuses") Collection<EmailStatus> statuses,
            @Param("retryBefore") LocalDateTime retryBefore,
            @Param("maxAttempts") int maxAttempts,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT n FROM LibraryNotification n
        JOIN FETCH n.borrowing b
        JOIN FETCH b.book
        JOIN FETCH n.member
        WHERE n.smsStatus IN :statuses
          AND (n.smsLastAttemptAt IS NULL OR n.smsLastAttemptAt <= :retryBefore)
          AND n.smsAttemptCount < :maxAttempts
        ORDER BY n.createdAt ASC, n.id ASC
        """)
    java.util.List<LibraryNotification> findSmsRetries(
            @Param("statuses") Collection<LibraryNotification.SmsStatus> statuses,
            @Param("retryBefore") LocalDateTime retryBefore,
            @Param("maxAttempts") int maxAttempts,
            Pageable pageable);

    java.util.Optional<LibraryNotification> findById(Long id);

    Page<LibraryNotification> findByMemberIdAndInAppVisibleTrueOrderByCreatedAtDescIdDesc(
            Long memberId, Pageable pageable);

    java.util.Optional<LibraryNotification> findByIdAndMemberIdAndInAppVisibleTrue(Long id, Long memberId);

    long countByMemberIdAndInAppVisibleTrueAndReadAtIsNull(Long memberId);
}
