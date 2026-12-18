package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.LibraryNotification;
import com.example.librarymanagementsystem.model.LibraryNotification.EmailStatus;
import com.example.librarymanagementsystem.model.LibraryNotification.ReminderType;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.LibraryNotificationRepository;
import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Slf4j
@ConditionalOnProperty(name = "library.notifications.enabled", havingValue = "true")
public class OverdueReminderService {
    private final BorrowingRepository borrowingRepository;
    private final LibraryNotificationRepository notificationRepository;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final Clock clock;
    private final int daysBeforeDue;
    private final int overdueRepeatDays;
    private final int retryMinutes;
    private final int maxAttempts;
    private final String configuredFrom;
    private final String mailUsername;

    public OverdueReminderService(BorrowingRepository borrowingRepository,
            LibraryNotificationRepository notificationRepository,
            ObjectProvider<JavaMailSender> mailSenderProvider,
            Clock clock,
            @Value("${library.notifications.days-before-due:2}") int daysBeforeDue,
            @Value("${library.notifications.overdue-repeat-days:1}") int overdueRepeatDays,
            @Value("${library.notifications.retry-minutes:30}") int retryMinutes,
            @Value("${library.notifications.max-attempts:5}") int maxAttempts,
            @Value("${library.notifications.from:}") String configuredFrom,
            @Value("${spring.mail.username:}") String mailUsername) {
        this.borrowingRepository = borrowingRepository;
        this.notificationRepository = notificationRepository;
        this.mailSenderProvider = mailSenderProvider;
        this.clock = clock;
        this.daysBeforeDue = Math.max(0, Math.min(daysBeforeDue, 30));
        this.overdueRepeatDays = Math.max(1, Math.min(overdueRepeatDays, 30));
        this.retryMinutes = Math.max(1, retryMinutes);
        this.maxAttempts = Math.max(1, Math.min(maxAttempts, 20));
        this.configuredFrom = configuredFrom;
        this.mailUsername = mailUsername;
    }

    @Scheduled(cron = "${library.notifications.reminder-cron:0 0 8 * * *}")
    @Transactional
    public void scheduleDueReminders() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<BorrowingRecord> candidates = borrowingRepository.findActiveBorrowingsDueBy(
                now.plusDays(daysBeforeDue));
        for (BorrowingRecord borrowing : candidates) {
            LocalDateTime dueDate = borrowing.getDueDate();
            if (dueDate == null) continue;
            if (dueDate.isAfter(now)) {
                LocalDateTime scheduledDate = dueDate.toLocalDate()
                        .minusDays(daysBeforeDue).atStartOfDay();
                if (!now.isBefore(scheduledDate)) {
                    createReminder(borrowing, ReminderType.DUE_SOON, scheduledDate);
                }
            } else {
                long daysOverdue = ChronoUnit.DAYS.between(dueDate.toLocalDate(), now.toLocalDate());
                if (daysOverdue % overdueRepeatDays == 0) {
                    LocalDateTime scheduledDate = dueDate.toLocalDate()
                            .plusDays(daysOverdue).atStartOfDay();
                    createReminder(borrowing, ReminderType.OVERDUE, scheduledDate);
                }
            }
        }
        dispatchPendingEmails(now);
    }

    @Scheduled(fixedDelayString = "${library.notifications.retry-delay-ms:1800000}")
    @Transactional
    public void retryPendingEmails() {
        dispatchPendingEmails(LocalDateTime.now(clock));
    }

    private void createReminder(BorrowingRecord borrowing, ReminderType type, LocalDateTime scheduledDate) {
        Long borrowingId = borrowing.getId();
        if (notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                borrowingId, type, scheduledDate)) return;

        Member member = borrowing.getMember();
        boolean emailEnabled = member.isEmailRemindersEnabled();
        boolean inAppEnabled = member.isInAppNotificationsEnabled();
        if (!emailEnabled && !inAppEnabled) return;

        String title = borrowing.getBook().getTitle();
        String due = borrowing.getDueDate().toString().replace('T', ' ');
        String message = type == ReminderType.DUE_SOON
                ? "'" + title + "' is due on " + due + ". Please return or renew it before the due date."
                : "'" + title + "' is overdue (due " + due + "). Please arrange its return.";
        LibraryNotification notification = new LibraryNotification();
        notification.setBorrowing(borrowing);
        notification.setMember(member);
        notification.setReminderType(type);
        notification.setScheduledDate(scheduledDate);
        notification.setMessage(message);
        notification.setInAppVisible(inAppEnabled);
        notification.setEmailStatus(emailEnabled ? EmailStatus.PENDING : EmailStatus.NOT_REQUESTED);
        notification.setCreatedAt(LocalDateTime.now(clock));
        notificationRepository.save(notification);
    }

    private void dispatchPendingEmails(LocalDateTime now) {
        List<LibraryNotification> pending = notificationRepository.findEmailRetries(
                List.of(EmailStatus.PENDING, EmailStatus.FAILED),
                now.minusMinutes(retryMinutes), maxAttempts, PageRequest.of(0, 100));
        for (LibraryNotification notification : pending) {
            sendEmail(notification, now);
        }
    }

    private void sendEmail(LibraryNotification notification, LocalDateTime now) {
        notification.setAttemptCount(notification.getAttemptCount() + 1);
        notification.setLastAttemptAt(now);
        try {
            String recipient = notification.getMember().getEmail();
            if (recipient == null || recipient.isBlank()) {
                throw new IllegalStateException("Member email address is missing.");
            }
            JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
            if (mailSender == null) {
                throw new IllegalStateException("SMTP is not configured; set MAIL_HOST and mail credentials.");
            }
            SimpleMailMessage message = new SimpleMailMessage();
            String from = configuredFrom == null || configuredFrom.isBlank() ? mailUsername : configuredFrom;
            if (from != null && !from.isBlank()) message.setFrom(from);
            message.setTo(recipient);
            message.setSubject(notification.getReminderType() == ReminderType.DUE_SOON
                    ? "Library reminder: book due soon" : "Library reminder: overdue book");
            message.setText("Hello " + notification.getMember().getFirstName() + ",\n\n"
                    + notification.getMessage() + "\n\nThank you,\nLibrary Management");
            mailSender.send(message);
            notification.setEmailStatus(EmailStatus.SENT);
            notification.setEmailSentAt(now);
            notification.setLastError(null);
        } catch (RuntimeException ex) {
            notification.setEmailStatus(EmailStatus.FAILED);
            String detail = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
            notification.setLastError(detail.substring(0, Math.min(detail.length(), 1000)));
            log.warn("Reminder email attempt {} failed for notification {}: {}",
                    notification.getAttemptCount(), notification.getId(), detail);
        }
        notificationRepository.save(notification);
    }

    @Transactional(readOnly = true)
    public Page<LibraryNotification> getVisibleNotifications(Pageable pageable) {
        return notificationRepository.findVisibleNotifications(pageable);
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        return notificationRepository.countByInAppVisibleTrueAndReadAtIsNull();
    }

    @Transactional
    public void markAsRead(Long id) {
        LibraryNotification notification = notificationRepository.findByIdAndInAppVisibleTrue(id)
                .orElseThrow(() -> new IllegalArgumentException("Notification not found."));
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now(clock));
            notificationRepository.save(notification);
        }
    }
}
