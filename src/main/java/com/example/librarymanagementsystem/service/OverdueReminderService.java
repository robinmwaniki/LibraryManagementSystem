package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.LibraryNotification;
import com.example.librarymanagementsystem.model.LibraryNotification.EmailStatus;
import com.example.librarymanagementsystem.model.LibraryNotification.SmsStatus;
import com.example.librarymanagementsystem.model.LibraryNotification.ReminderType;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.LibraryNotificationRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Slf4j
public class OverdueReminderService {
    private final BorrowingRepository borrowingRepository;
    private final LibraryNotificationRepository notificationRepository;
    private final LibrarySettingsService settingsService;
    private final List<NotificationChannelProvider> providers;
    private final Clock clock;
    private final int daysBeforeDue;
    private final int overdueRepeatDays;
    private final int retryMinutes;
    private final int maxAttempts;

    public OverdueReminderService(BorrowingRepository borrowingRepository,
            LibraryNotificationRepository notificationRepository,
            LibrarySettingsService settingsService,
            List<NotificationChannelProvider> providers,
            Clock clock,
            @Value("${library.notifications.days-before-due:2}") int daysBeforeDue,
            @Value("${library.notifications.overdue-repeat-days:1}") int overdueRepeatDays,
            @Value("${library.notifications.retry-minutes:30}") int retryMinutes,
            @Value("${library.notifications.max-attempts:5}") int maxAttempts) {
        this.borrowingRepository = borrowingRepository;
        this.notificationRepository = notificationRepository;
        this.settingsService = settingsService;
        this.providers = providers == null ? List.of() : List.copyOf(providers);
        this.clock = clock;
        this.daysBeforeDue = Math.max(0, Math.min(daysBeforeDue, 30));
        this.overdueRepeatDays = Math.max(1, Math.min(overdueRepeatDays, 30));
        this.retryMinutes = Math.max(1, retryMinutes);
        this.maxAttempts = Math.max(1, Math.min(maxAttempts, 20));
    }

    @Transactional
    public void scheduleDueReminders() {
        LocalDateTime now = LocalDateTime.now(clock);
        List<BorrowingRecord> candidates = borrowingRepository.findActiveBorrowingsDueBy(now.plusDays(daysBeforeDue + 1L));
        for (BorrowingRecord borrowing : candidates) {
            LocalDateTime dueDate = borrowing.getDueDate();
            if (dueDate == null) continue;
            if (dueDate.isAfter(now)) {
                LocalDateTime scheduledDate = dueDate.toLocalDate().minusDays(daysBeforeDue).atStartOfDay();
                if (!now.isBefore(scheduledDate)) createReminder(borrowing, ReminderType.DUE_SOON, scheduledDate);
            } else {
                long daysOverdue = ChronoUnit.DAYS.between(dueDate.toLocalDate(), now.toLocalDate());
                if (daysOverdue % overdueRepeatDays == 0) {
                    LocalDateTime scheduledDate = dueDate.toLocalDate().plusDays(daysOverdue).atStartOfDay();
                    createReminder(borrowing, ReminderType.OVERDUE, scheduledDate);
                }
            }
        }
        dispatchPendingDeliveries(now);
    }

    @Transactional public void retryPendingEmails() { dispatchPendingEmails(LocalDateTime.now(clock)); }
    @Transactional public void retryPendingSms() { dispatchPendingSms(LocalDateTime.now(clock)); }
    @Transactional public void retryPendingDeliveries() { dispatchPendingDeliveries(LocalDateTime.now(clock)); }

    private void createReminder(BorrowingRecord borrowing, ReminderType type, LocalDateTime scheduledDate) {
        Long borrowingId = borrowing.getId();
        if (notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(borrowingId, type, scheduledDate)) return;
        Member member = borrowing.getMember();
        var settings = settingsService.getSettings();
        boolean emailEnabled = settings.isEmailNotificationsEnabled() && member.isEmailRemindersEnabled();
        boolean smsEnabled = settings.isSmsNotificationsEnabled() && member.isSmsRemindersEnabled();
        boolean inAppEnabled = settings.isInAppNotificationsEnabled() && member.isInAppNotificationsEnabled();
        if (!emailEnabled && !smsEnabled && !inAppEnabled) return;
        String due = borrowing.getDueDate().toString().replace('T', ' ');
        String title = borrowing.getBook().getTitle();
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
        notification.setSmsStatus(smsEnabled ? SmsStatus.PENDING : SmsStatus.NOT_REQUESTED);
        notification.setCreatedAt(LocalDateTime.now(clock));
        notificationRepository.save(notification);
    }

    private void dispatchPendingDeliveries(LocalDateTime now) {
        dispatchPendingEmails(now);
        dispatchPendingSms(now);
    }

    private void dispatchPendingEmails(LocalDateTime now) {
        notificationRepository.findEmailRetries(List.of(EmailStatus.PENDING, EmailStatus.FAILED),
                now.minusMinutes(retryMinutes), maxAttempts, PageRequest.of(0, 100))
                .forEach(notification -> sendEmail(notification, now));
    }

    private void dispatchPendingSms(LocalDateTime now) {
        notificationRepository.findSmsRetries(List.of(SmsStatus.PENDING, SmsStatus.FAILED),
                now.minusMinutes(retryMinutes), maxAttempts, PageRequest.of(0, 100))
                .forEach(notification -> sendSms(notification, now));
    }

    private void sendEmail(LibraryNotification notification, LocalDateTime now) {
        if (!settingsService.getSettings().isEmailNotificationsEnabled()
                || !notification.getMember().isEmailRemindersEnabled()) {
            notification.setEmailStatus(EmailStatus.NOT_REQUESTED);
            notificationRepository.save(notification);
            return;
        }
        notification.setAttemptCount(notification.getAttemptCount() + 1);
        notification.setLastAttemptAt(now);
        try {
            NotificationChannelProvider provider = provider(NotificationChannelProvider.Channel.EMAIL);
            if (provider == null) throw new IllegalStateException("No email notification provider is configured.");
            provider.send(notification.getMember(), subject(notification), emailBody(notification));
            notification.setEmailStatus(EmailStatus.SENT);
            notification.setEmailSentAt(now);
            notification.setLastError(null);
        } catch (RuntimeException ex) {
            notification.setEmailStatus(EmailStatus.FAILED);
            notification.setLastError(error(ex));
            log.warn("Reminder email attempt {} failed for notification {}: {}", notification.getAttemptCount(), notification.getId(), notification.getLastError());
        }
        notificationRepository.save(notification);
    }

    private void sendSms(LibraryNotification notification, LocalDateTime now) {
        if (!settingsService.getSettings().isSmsNotificationsEnabled()
                || !notification.getMember().isSmsRemindersEnabled()) {
            notification.setSmsStatus(SmsStatus.NOT_REQUESTED);
            notificationRepository.save(notification);
            return;
        }
        notification.setSmsAttemptCount(notification.getSmsAttemptCount() + 1);
        notification.setSmsLastAttemptAt(now);
        try {
            NotificationChannelProvider provider = provider(NotificationChannelProvider.Channel.SMS);
            if (provider == null) throw new IllegalStateException("No SMS notification provider is configured.");
            provider.send(notification.getMember(), subject(notification), notification.getMessage());
            notification.setSmsStatus(SmsStatus.SENT);
            notification.setSmsSentAt(now);
            notification.setSmsLastError(null);
        } catch (RuntimeException ex) {
            notification.setSmsStatus(SmsStatus.FAILED);
            notification.setSmsLastError(error(ex));
            log.warn("Reminder SMS attempt {} failed for notification {}: {}", notification.getSmsAttemptCount(), notification.getId(), notification.getSmsLastError());
        }
        notificationRepository.save(notification);
    }

    private NotificationChannelProvider provider(NotificationChannelProvider.Channel channel) {
        return providers.stream().filter(candidate -> candidate.channel() == channel).findFirst().orElse(null);
    }
    private String subject(LibraryNotification notification) {
        return notification.getReminderType() == ReminderType.DUE_SOON
                ? "Library reminder: book due soon" : "Library reminder: overdue book";
    }
    private String emailBody(LibraryNotification notification) {
        return "Hello " + notification.getMember().getFirstName() + ",\n\n"
                + notification.getMessage() + "\n\nThank you,\nLibrary Management";
    }
    private String error(RuntimeException ex) {
        // Provider exception messages can contain recipient data, response bodies, URLs, or credentials.
        // Persist only the exception type; keep the detailed payload out of logs and notification rows.
        return ex.getClass().getSimpleName() + ": provider delivery failed.";
    }

    @Transactional(readOnly = true)
    public Page<LibraryNotification> getVisibleNotifications(Pageable pageable) { return notificationRepository.findVisibleNotifications(pageable); }
    @Transactional(readOnly = true)
    public Page<LibraryNotification> getMemberNotifications(Member member, Pageable pageable) {
        if (!settingsService.getSettings().isInAppNotificationsEnabled() || !member.isInAppNotificationsEnabled()) {
            return Page.empty(pageable);
        }
        return notificationRepository.findByMemberIdAndInAppVisibleTrueOrderByCreatedAtDescIdDesc(member.getId(), pageable);
    }

    @Transactional(readOnly = true)
    public long getMemberUnreadCount(Member member) {
        if (!settingsService.getSettings().isInAppNotificationsEnabled() || !member.isInAppNotificationsEnabled()) return 0;
        return notificationRepository.countByMemberIdAndInAppVisibleTrueAndReadAtIsNull(member.getId());
    }

    @Transactional
    public void markMemberNotificationAsRead(Long id, Member member) {
        if (!settingsService.getSettings().isInAppNotificationsEnabled() || !member.isInAppNotificationsEnabled()) {
            throw new IllegalStateException("In-app reminders are disabled in your notification preferences.");
        }
        LibraryNotification notification = notificationRepository.findByIdAndMemberIdAndInAppVisibleTrue(id, member.getId())
                .orElseThrow(() -> new IllegalArgumentException("Notification not found."));
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now(clock));
            notificationRepository.save(notification);
        }
    }

    @Transactional(readOnly = true)
    public long getUnreadCount() {
        if (!settingsService.getSettings().isInAppNotificationsEnabled()) return 0;
        return notificationRepository.countByInAppVisibleTrueAndReadAtIsNull();
    }
    @Transactional
    public void markAsRead(Long id) {
        LibraryNotification notification = notificationRepository.findById(id).orElseThrow(() -> new IllegalArgumentException("Notification not found."));
        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now(clock));
            notificationRepository.save(notification);
        }
    }
}