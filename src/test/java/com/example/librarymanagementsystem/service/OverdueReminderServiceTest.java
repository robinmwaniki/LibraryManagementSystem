package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.LibraryNotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageRequest;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OverdueReminderServiceTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 18, 8, 0);
    private BorrowingRepository borrowingRepository;
    private LibraryNotificationRepository notificationRepository;
    private LibrarySettingsService settingsService;
    private NotificationChannelProvider emailProvider;
    private NotificationChannelProvider smsProvider;
    private LibrarySettings settings;
    private OverdueReminderService service;

    @BeforeEach
    void setUp() {
        borrowingRepository = mock(BorrowingRepository.class);
        notificationRepository = mock(LibraryNotificationRepository.class);
        settingsService = mock(LibrarySettingsService.class);
        emailProvider = mock(NotificationChannelProvider.class);
        smsProvider = mock(NotificationChannelProvider.class);
        when(emailProvider.channel()).thenReturn(NotificationChannelProvider.Channel.EMAIL);
        when(smsProvider.channel()).thenReturn(NotificationChannelProvider.Channel.SMS);
        settings = new LibrarySettings();
        when(settingsService.getSettings()).thenReturn(settings);
        when(notificationRepository.findEmailRetries(anyCollection(), any(), anyInt(), any(PageRequest.class))).thenReturn(List.of());
        when(notificationRepository.findSmsRetries(anyCollection(), any(), anyInt(), any(PageRequest.class))).thenReturn(List.of());
        Clock clock = Clock.fixed(Instant.parse("2026-12-18T05:00:00Z"), ZoneId.of("Africa/Nairobi"));
        service = new OverdueReminderService(borrowingRepository, notificationRepository, settingsService,
                List.of(emailProvider, smsProvider), clock, 2, 1, 30, 5);
    }

    @Test
    void createsAndEmailsDueSoonReminderAtConfiguredLeadDate() {
        BorrowingRecord loan = loan(41L, NOW.plusDays(2).withHour(12));
        AtomicReference<LibraryNotification> saved = new AtomicReference<>();
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                41L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> {
            LibraryNotification value = invocation.getArgument(0); saved.set(value); return value;
        });
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenAnswer(invocation -> saved.get() == null ? List.of() : List.of(saved.get()));

        service.scheduleDueReminders();

        LibraryNotification notification = saved.get();
        assertNotNull(notification);
        assertEquals(LibraryNotification.ReminderType.DUE_SOON, notification.getReminderType());
        assertEquals(NOW.toLocalDate().atStartOfDay(), notification.getScheduledDate());
        assertEquals(LibraryNotification.EmailStatus.SENT, notification.getEmailStatus());
        assertEquals(LibraryNotification.SmsStatus.NOT_REQUESTED, notification.getSmsStatus());
        assertEquals(1, notification.getAttemptCount());
        assertNotNull(notification.getEmailSentAt());
        verify(emailProvider).send(eq(loan.getMember()), contains("due soon"), contains("Test book"));
        verifyNoInteractions(smsProvider);
    }

    @Test
    void doesNotCreateDuplicateReminderForSameLoanAndReminderDate() {
        BorrowingRecord loan = loan(42L, NOW.plusDays(2).withHour(12));
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                42L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(true);
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class))).thenReturn(List.of());
        when(notificationRepository.findSmsRetries(anyCollection(), any(), eq(5), any(PageRequest.class))).thenReturn(List.of());
        service.scheduleDueReminders();
        verify(notificationRepository, never()).save(any());
        verifyNoInteractions(emailProvider, smsProvider);
    }

    @Test
    void respectsMemberOptOutForAllChannels() {
        BorrowingRecord loan = loan(43L, NOW.plusDays(2).withHour(12));
        loan.getMember().setEmailRemindersEnabled(false);
        loan.getMember().setInAppNotificationsEnabled(false);
        loan.getMember().setSmsRemindersEnabled(false);
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                43L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class))).thenReturn(List.of());
        when(notificationRepository.findSmsRetries(anyCollection(), any(), eq(5), any(PageRequest.class))).thenReturn(List.of());
        service.scheduleDueReminders();
        verify(notificationRepository, never()).save(any());
        verifyNoInteractions(emailProvider, smsProvider);
    }

    @Test
    void recordsFailedEmailAndErrorForRetry() {
        BorrowingRecord loan = loan(44L, NOW.plusDays(2).withHour(12));
        AtomicReference<LibraryNotification> saved = new AtomicReference<>();
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                44L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> {
            LibraryNotification value = invocation.getArgument(0); saved.set(value); return value;
        });
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenAnswer(invocation -> saved.get() == null ? List.of() : List.of(saved.get()));
        doThrow(new IllegalStateException("SMTP failed for reader@example.org; Authorization: Bearer secret-token"))
                .when(emailProvider).send(any(), anyString(), anyString());

        service.scheduleDueReminders();

        assertEquals(LibraryNotification.EmailStatus.FAILED, saved.get().getEmailStatus());
        assertEquals(1, saved.get().getAttemptCount());
        assertEquals("IllegalStateException: provider delivery failed.", saved.get().getLastError());
        assertFalse(saved.get().getLastError().contains("reader@example.org"));
        assertFalse(saved.get().getLastError().contains("secret-token"));
    }

    @Test
    void sendsSmsOnlyWhenBothLibraryAndMemberHaveOptedIn() {
        settings.setEmailNotificationsEnabled(false);
        settings.setInAppNotificationsEnabled(false);
        settings.setSmsNotificationsEnabled(true);
        BorrowingRecord loan = loan(45L, NOW.plusDays(2).withHour(12));
        loan.getMember().setSmsRemindersEnabled(true);
        AtomicReference<LibraryNotification> saved = new AtomicReference<>();
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                45L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> {
            LibraryNotification value = invocation.getArgument(0); saved.set(value); return value;
        });
        when(notificationRepository.findSmsRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenAnswer(invocation -> saved.get() == null ? List.of() : List.of(saved.get()));

        service.scheduleDueReminders();

        assertEquals(LibraryNotification.SmsStatus.SENT, saved.get().getSmsStatus());
        assertEquals(1, saved.get().getSmsAttemptCount());
        assertNotNull(saved.get().getSmsSentAt());
        verify(smsProvider).send(eq(loan.getMember()), contains("due soon"), contains("Test book"));
        verify(emailProvider, never()).send(any(), anyString(), anyString());
    }

    @Test
    void recordsSmsProviderFailuresWithoutAffectingOtherChannels() {
        settings.setEmailNotificationsEnabled(false);
        settings.setInAppNotificationsEnabled(true);
        settings.setSmsNotificationsEnabled(true);
        BorrowingRecord loan = loan(46L, NOW.plusDays(2).withHour(12));
        loan.getMember().setSmsRemindersEnabled(true);
        AtomicReference<LibraryNotification> saved = new AtomicReference<>();
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                46L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> {
            LibraryNotification value = invocation.getArgument(0); saved.set(value); return value;
        });
        when(notificationRepository.findSmsRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenAnswer(invocation -> saved.get() == null ? List.of() : List.of(saved.get()));
        doThrow(new IllegalStateException("SMS gateway failed for +254700000000; api_key=secret-token"))
                .when(smsProvider).send(any(), anyString(), anyString());

        service.scheduleDueReminders();

        assertEquals(LibraryNotification.SmsStatus.FAILED, saved.get().getSmsStatus());
        assertEquals(1, saved.get().getSmsAttemptCount());
        assertEquals("IllegalStateException: provider delivery failed.", saved.get().getSmsLastError());
        assertFalse(saved.get().getSmsLastError().contains("+254700000000"));
        assertFalse(saved.get().getSmsLastError().contains("secret-token"));
        assertTrue(saved.get().isInAppVisible());
    }

    @Test
    void createsOverdueReminderUsingRepeatDaySchedule() {
        BorrowingRecord loan = loan(47L, NOW.minusDays(1));
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                47L, LibraryNotification.ReminderType.OVERDUE, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class))).thenReturn(List.of());
        when(notificationRepository.findSmsRetries(anyCollection(), any(), eq(5), any(PageRequest.class))).thenReturn(List.of());
        service.scheduleDueReminders();
        verify(notificationRepository).save(argThat(value ->
                value.getReminderType() == LibraryNotification.ReminderType.OVERDUE
                        && value.getScheduledDate().equals(NOW.toLocalDate().atStartOfDay())));
    }


    @Test
    void queuedDeliveriesAreSuppressedWhenMemberOptedOutBeforeRetry() {
        settings.setSmsNotificationsEnabled(true);
        LibraryNotification notification = new LibraryNotification();
        Member member = new Member();
        member.setEmailRemindersEnabled(false);
        member.setSmsRemindersEnabled(false);
        notification.setMember(member);
        notification.setEmailStatus(LibraryNotification.EmailStatus.PENDING);
        notification.setSmsStatus(LibraryNotification.SmsStatus.PENDING);
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenReturn(List.of(notification));
        when(notificationRepository.findSmsRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenReturn(List.of(notification));

        service.retryPendingDeliveries();

        assertEquals(LibraryNotification.EmailStatus.NOT_REQUESTED, notification.getEmailStatus());
        assertEquals(LibraryNotification.SmsStatus.NOT_REQUESTED, notification.getSmsStatus());
        assertEquals(0, notification.getAttemptCount());
        assertEquals(0, notification.getSmsAttemptCount());
        verifyNoInteractions(emailProvider, smsProvider);
    }

    @Test
    void emailRetryDoesNotDispatchSmsAndSmsRetryDoesNotDispatchEmail() {
        service.retryPendingEmails();
        verify(notificationRepository).findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class));
        verify(notificationRepository, never()).findSmsRetries(anyCollection(), any(), anyInt(), any(PageRequest.class));
        clearInvocations(notificationRepository);

        service.retryPendingSms();
        verify(notificationRepository).findSmsRetries(anyCollection(), any(), eq(5), any(PageRequest.class));
        verify(notificationRepository, never()).findEmailRetries(anyCollection(), any(), anyInt(), any(PageRequest.class));
    }

    @Test
    void unreadCountIncludesOnlyVisibleInAppNotifications() {
        when(notificationRepository.countByInAppVisibleTrueAndReadAtIsNull()).thenReturn(3L);
        assertEquals(3L, service.getUnreadCount());
        verify(notificationRepository).countByInAppVisibleTrueAndReadAtIsNull();
    }

    private BorrowingRecord loan(Long id, LocalDateTime dueDate) {
        Member member = new Member(); member.setId(7L); member.setFirstName("Robin");
        member.setEmail("member@example.org"); member.setPhone("+254700000000");
        member.setEmailRemindersEnabled(true); member.setInAppNotificationsEnabled(true);
        Book book = new Book(); book.setId(9L); book.setTitle("Test book");
        BorrowingRecord loan = new BorrowingRecord(); loan.setId(id); loan.setMember(member);
        loan.setBook(book); loan.setDueDate(dueDate); loan.setStatus(BorrowingRecord.BorrowStatus.BORROWED);
        return loan;
    }
}