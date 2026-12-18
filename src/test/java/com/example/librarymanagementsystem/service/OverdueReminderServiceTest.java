package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.LibraryNotification;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.LibraryNotificationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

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
    private ObjectProvider<JavaMailSender> senderProvider;
    private JavaMailSender mailSender;
    private OverdueReminderService service;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        borrowingRepository = mock(BorrowingRepository.class);
        notificationRepository = mock(LibraryNotificationRepository.class);
        senderProvider = mock(ObjectProvider.class);
        mailSender = mock(JavaMailSender.class);
        when(senderProvider.getIfAvailable()).thenReturn(mailSender);
        Clock clock = Clock.fixed(Instant.parse("2026-12-18T05:00:00Z"), ZoneId.of("Africa/Nairobi"));
        service = new OverdueReminderService(borrowingRepository, notificationRepository, senderProvider,
                clock, 2, 1, 30, 5, "library@example.org", "smtp@example.org");
    }

    @Test
    void createsAndEmailsDueSoonReminderAtConfiguredLeadDate() {
        BorrowingRecord loan = loan(41L, NOW.plusDays(2).withHour(12));
        AtomicReference<LibraryNotification> saved = new AtomicReference<>();
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                41L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> {
            LibraryNotification value = invocation.getArgument(0);
            saved.set(value);
            return value;
        });
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenAnswer(invocation -> saved.get() == null ? List.of() : List.of(saved.get()));

        service.scheduleDueReminders();

        LibraryNotification notification = saved.get();
        assertNotNull(notification);
        assertEquals(LibraryNotification.ReminderType.DUE_SOON, notification.getReminderType());
        assertEquals(NOW.toLocalDate().atStartOfDay(), notification.getScheduledDate());
        assertEquals(LibraryNotification.EmailStatus.SENT, notification.getEmailStatus());
        assertEquals(1, notification.getAttemptCount());
        assertNotNull(notification.getEmailSentAt());
        verify(mailSender).send(any(SimpleMailMessage.class));
    }

    @Test
    void doesNotCreateDuplicateReminderForSameLoanAndReminderDate() {
        BorrowingRecord loan = loan(42L, NOW.plusDays(2).withHour(12));
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                42L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(true);
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenReturn(List.of());

        service.scheduleDueReminders();

        verify(notificationRepository, never()).save(any());
        verifyNoInteractions(mailSender);
    }

    @Test
    void respectsMemberOptOutForBothReminderChannels() {
        BorrowingRecord loan = loan(43L, NOW.plusDays(2).withHour(12));
        loan.getMember().setEmailRemindersEnabled(false);
        loan.getMember().setInAppNotificationsEnabled(false);
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                43L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenReturn(List.of());

        service.scheduleDueReminders();

        verify(notificationRepository, never()).save(any());
        verifyNoInteractions(mailSender);
    }

    @Test
    void recordsFailedEmailAndErrorForRetry() {
        BorrowingRecord loan = loan(44L, NOW.plusDays(2).withHour(12));
        AtomicReference<LibraryNotification> saved = new AtomicReference<>();
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                44L, LibraryNotification.ReminderType.DUE_SOON, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> {
            LibraryNotification value = invocation.getArgument(0);
            saved.set(value);
            return value;
        });
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenAnswer(invocation -> saved.get() == null ? List.of() : List.of(saved.get()));
        doThrow(new IllegalStateException("SMTP connection refused"))
                .when(mailSender).send(any(SimpleMailMessage.class));

        service.scheduleDueReminders();

        assertEquals(LibraryNotification.EmailStatus.FAILED, saved.get().getEmailStatus());
        assertEquals(1, saved.get().getAttemptCount());
        assertTrue(saved.get().getLastError().contains("SMTP connection refused"));
    }

    @Test
    void createsOverdueReminderUsingRepeatDaySchedule() {
        BorrowingRecord loan = loan(45L, NOW.minusDays(1));
        when(borrowingRepository.findActiveBorrowingsDueBy(any())).thenReturn(List.of(loan));
        when(notificationRepository.existsByBorrowingIdAndReminderTypeAndScheduledDate(
                45L, LibraryNotification.ReminderType.OVERDUE, NOW.toLocalDate().atStartOfDay())).thenReturn(false);
        when(notificationRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(notificationRepository.findEmailRetries(anyCollection(), any(), eq(5), any(PageRequest.class)))
                .thenReturn(List.of());

        service.scheduleDueReminders();

        verify(notificationRepository).save(argThat(value ->
                value.getReminderType() == LibraryNotification.ReminderType.OVERDUE
                        && value.getScheduledDate().equals(NOW.toLocalDate().atStartOfDay())));
    }

    private BorrowingRecord loan(Long id, LocalDateTime dueDate) {
        Member member = new Member();
        member.setId(7L);
        member.setFirstName("Robin");
        member.setEmail("member@example.org");
        member.setEmailRemindersEnabled(true);
        member.setInAppNotificationsEnabled(true);
        Book book = new Book();
        book.setId(9L);
        book.setTitle("Test book");
        BorrowingRecord loan = new BorrowingRecord();
        loan.setId(id);
        loan.setMember(member);
        loan.setBook(book);
        loan.setDueDate(dueDate);
        loan.setStatus(BorrowingRecord.BorrowStatus.BORROWED);
        return loan;
    }
}
