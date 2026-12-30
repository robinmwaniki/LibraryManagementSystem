package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.BookReservation;
import com.example.librarymanagementsystem.model.BookReservation.ReservationStatus;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.BookReservationRepository;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import jakarta.persistence.EntityManager;
import org.springframework.test.util.ReflectionTestUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationServiceTest {
    @Mock private BookReservationRepository reservationRepository;
    @Mock private BookRepository bookRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private BorrowingRepository borrowingRepository;
    @Mock private LibrarySettingsService librarySettingsService;
    @Mock private AuditService auditService;
    @Mock private EntityManager entityManager;
    @InjectMocks private ReservationService reservationService;

    @BeforeEach
    void injectAuditService() {
        reservationService.setAuditService(auditService);
        ReflectionTestUtils.setField(reservationService, "entityManager", entityManager);
    }

    @Test
    void reservesAvailableCopyImmediatelyAndHoldsInventory() {
        Book book = book(1L, 2);
        Member member = member(2L);
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(2L)).thenReturn(Optional.of(member));
        when(reservationRepository.save(any(BookReservation.class))).thenAnswer(i -> i.getArgument(0));

        BookReservation reservation = reservationService.reserveBook(1L, 2L);

        assertEquals(ReservationStatus.READY, reservation.getStatus());
        assertNotNull(reservation.getReadyAt());
        assertNotNull(reservation.getExpiresAt());
        assertEquals(1, book.getAvailableCopies());
        verify(bookRepository).save(book);
    }

    @Test
    void queuesReservationWhenNoCopiesAreAvailable() {
        Book book = book(1L, 0);
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(2L)).thenReturn(Optional.of(member(2L)));
        when(reservationRepository.save(any(BookReservation.class))).thenAnswer(i -> i.getArgument(0));

        BookReservation reservation = reservationService.reserveBook(1L, 2L);

        assertEquals(ReservationStatus.WAITING, reservation.getStatus());
        assertNull(reservation.getExpiresAt());
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void preventsDuplicateActiveReservationForSameMemberAndBook() {
        Book book = book(1L, 0);
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findById(2L)).thenReturn(Optional.of(member(2L)));
        when(reservationRepository.existsByBookIdAndMemberIdAndStatusIn(eq(1L), eq(2L), anyList()))
                .thenReturn(true);

        assertThrows(IllegalStateException.class, () -> reservationService.reserveBook(1L, 2L));
        verify(reservationRepository, never()).save(any(BookReservation.class));
    }

    @Test
    void memberCannotCancelAnotherMembersReservationByGuessingItsId() {
        Book book = book(1L, 0);
        BookReservation reservation = reservation(10L, book, member(2L), ReservationStatus.WAITING);
        when(reservationRepository.findById(10L)).thenReturn(Optional.of(reservation));
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(reservationRepository.findExpiredReadyReservationsForBook(eq(1L), eq(ReservationStatus.READY),
                any(LocalDateTime.class))).thenReturn(List.of());
        when(reservationRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(reservation));

        assertThrows(IllegalArgumentException.class, () -> reservationService.cancelReservation(10L, 99L));

        assertEquals(ReservationStatus.WAITING, reservation.getStatus());
        verify(reservationRepository, never()).save(any(BookReservation.class));
        verify(bookRepository, never()).save(any(Book.class));
    }

    @Test
    void cancellationReleasesReadyCopyAndServesNextWaitingMember() {
        Book book = book(1L, 0);
        BookReservation ready = reservation(11L, book, member(2L), ReservationStatus.READY);
        BookReservation waiting = reservation(12L, book, member(3L), ReservationStatus.WAITING);
        when(reservationRepository.findById(11L)).thenReturn(Optional.of(ready));
        when(reservationRepository.findByIdForUpdate(11L)).thenReturn(Optional.of(ready));
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(reservationRepository.findByBookIdAndStatusOrderByCreatedAtAscIdAsc(1L, ReservationStatus.WAITING))
                .thenReturn(List.of(waiting), List.of());
        when(reservationRepository.save(any(BookReservation.class))).thenAnswer(i -> i.getArgument(0));

        BookReservation cancelled = reservationService.cancelReservation(11L, 2L);

        assertEquals(ReservationStatus.CANCELLED, cancelled.getStatus());
        assertEquals(ReservationStatus.READY, waiting.getStatus());
        assertNotNull(waiting.getExpiresAt());
        assertEquals(0, book.getAvailableCopies());
        verify(bookRepository, atLeastOnce()).save(book);
    }

    @Test
    void expiresReadyReservationAndPromotesNextMemberInFifoOrder() {
        Book book = book(1L, 0);
        BookReservation expired = reservation(21L, book, member(2L), ReservationStatus.READY);
        expired.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        BookReservation waiting = reservation(22L, book, member(3L), ReservationStatus.WAITING);
        when(reservationRepository.findExpiredReadyReservations(eq(ReservationStatus.READY), any(LocalDateTime.class)))
                .thenReturn(List.of(expired));
        when(reservationRepository.findExpiredReadyReservationsForBook(eq(1L), eq(ReservationStatus.READY),
                any(LocalDateTime.class))).thenReturn(List.of(expired));
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(reservationRepository.findByIdForUpdate(21L)).thenReturn(Optional.of(expired));
        when(reservationRepository.findByBookIdAndStatusOrderByCreatedAtAscIdAsc(1L, ReservationStatus.WAITING))
                .thenReturn(List.of(waiting), List.of());
        when(reservationRepository.save(any(BookReservation.class))).thenAnswer(i -> i.getArgument(0));

        reservationService.expireReservations();

        assertEquals(ReservationStatus.EXPIRED, expired.getStatus());
        assertEquals(ReservationStatus.READY, waiting.getStatus());
        assertNotNull(waiting.getExpiresAt());
        assertEquals(0, book.getAvailableCopies());
    }

    @Test
    void collectionCreatesLoanAndMarksReservationCollected() {
        Book book = book(1L, 0);
        Member member = member(2L);
        BookReservation ready = reservation(31L, book, member, ReservationStatus.READY);
        ready.setExpiresAt(LocalDateTime.now().plusDays(1));
        LibrarySettings settings = new LibrarySettings();
        settings.setLoanPeriodDays(14);

        when(reservationRepository.findById(31L)).thenReturn(Optional.of(ready));
        when(reservationRepository.findByIdForUpdate(31L)).thenReturn(Optional.of(ready));
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(memberRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(member));
        when(borrowingRepository.countActiveBorrowingsByMemberId(2L)).thenReturn(0L);
        when(reservationRepository.claimReadyForCollection(anyLong(), any(ReservationStatus.class),
                any(ReservationStatus.class), any(LocalDateTime.class))).thenReturn(1);
        when(librarySettingsService.getSettings()).thenReturn(settings);
        when(borrowingRepository.save(any(BorrowingRecord.class))).thenAnswer(i -> { BorrowingRecord loan = i.getArgument(0); loan.setId(99L); return loan; });
        when(reservationRepository.save(any(BookReservation.class))).thenAnswer(i -> i.getArgument(0));

        BookReservation collected = reservationService.collectReservation(31L);

        assertEquals(ReservationStatus.COLLECTED, collected.getStatus());
        verify(borrowingRepository).save(argThat(loan ->
                loan.getBook().getId().equals(1L)
                        && loan.getMember().getId().equals(2L)
                        && loan.getDueDate().isAfter(loan.getBorrowDate())));
        verify(auditService).record(eq("RESERVATION_COLLECTED"), eq("BORROWING"), eq(99L),
                isNull(), contains("reservationId=31,bookId=1,memberId=2,dueDate="));
    }

    @Test
    void collectionRejectsExpiredHoldAndDoesNotCreateLoan() {
        Book book = book(1L, 0);
        BookReservation expired = reservation(32L, book, member(2L), ReservationStatus.READY);
        expired.setExpiresAt(LocalDateTime.now().minusMinutes(1));
        when(reservationRepository.findById(32L)).thenReturn(Optional.of(expired));
        when(reservationRepository.findByIdForUpdate(32L)).thenReturn(Optional.of(expired));
        when(reservationRepository.findExpiredReadyReservationsForBook(eq(1L), eq(ReservationStatus.READY),
                any(LocalDateTime.class))).thenReturn(List.of(expired));
        when(bookRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(book));
        when(reservationRepository.findByBookIdAndStatusOrderByCreatedAtAscIdAsc(1L, ReservationStatus.WAITING))
                .thenReturn(List.of());
        when(reservationRepository.save(any(BookReservation.class))).thenAnswer(i -> i.getArgument(0));

        assertThrows(IllegalStateException.class, () -> reservationService.collectReservation(32L));

        assertEquals(ReservationStatus.EXPIRED, expired.getStatus());
        verify(borrowingRepository, never()).save(any(BorrowingRecord.class));
        verify(reservationRepository).save(expired);
    }

    @Test
    void queueDetailsExposeStableFifoPositionsAndEstimatedAvailability() {
        Book book = book(1L, 0);
        LocalDateTime requestedAt = LocalDateTime.now().minusHours(2);
        BookReservation first = reservation(41L, book, member(4L), ReservationStatus.WAITING);
        BookReservation second = reservation(42L, book, member(5L), ReservationStatus.WAITING);
        BookReservation third = reservation(43L, book, member(7L), ReservationStatus.WAITING);
        first.setCreatedAt(requestedAt);
        second.setCreatedAt(requestedAt);
        third.setCreatedAt(requestedAt);
        LocalDateTime nextDue = LocalDateTime.now().plusDays(3);
        LocalDateTime secondDue = nextDue.plusDays(5);
        LibrarySettings settings = new LibrarySettings();
        settings.setLoanPeriodDays(14);

        when(reservationRepository.findByBookIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(List.of(first, second, third));
        when(reservationRepository.findWaitingQueuePositions(List.of(41L, 42L, 43L))).thenReturn(List.of(
                queuePosition(41L, 1), queuePosition(42L, 2), queuePosition(43L, 3)));
        when(borrowingRepository.findOutstandingDueDatesForBook(1L)).thenReturn(List.of(nextDue, secondDue));
        when(librarySettingsService.getSettings()).thenReturn(settings);

        List<BookReservation> queue = reservationService.getBookQueue(1L);

        assertEquals(1, queue.get(0).getQueuePosition());
        assertEquals(2, queue.get(1).getQueuePosition());
        assertEquals(3, queue.get(2).getQueuePosition());
        assertEquals(nextDue, queue.get(0).getEstimatedAvailabilityAt());
        assertEquals(secondDue, queue.get(1).getEstimatedAvailabilityAt());
        assertEquals(secondDue.plusDays(14), queue.get(2).getEstimatedAvailabilityAt());
        verify(reservationRepository, times(1)).findWaitingQueuePositions(List.of(41L, 42L, 43L));
        verify(reservationRepository, never()).countWaitingReservationsAhead(anyLong(), any(), any(), anyLong());
    }

    @Test
    void waitingQueueWithoutOutstandingLoanHasNoMisleadingAvailabilityEstimate() {
        Book book = book(1L, 0);
        BookReservation waiting = reservation(51L, book, member(6L), ReservationStatus.WAITING);
        when(reservationRepository.findByBookIdOrderByCreatedAtAscIdAsc(1L)).thenReturn(List.of(waiting));
        when(reservationRepository.findWaitingQueuePositions(List.of(51L)))
                .thenReturn(List.of(queuePosition(51L, 1)));
        when(borrowingRepository.findOutstandingDueDatesForBook(1L)).thenReturn(List.of());
        LibrarySettings settings = new LibrarySettings();
        settings.setLoanPeriodDays(14);
        when(librarySettingsService.getSettings()).thenReturn(settings);

        BookReservation result = reservationService.getBookQueue(1L).get(0);

        assertEquals(1, result.getQueuePosition());
        assertNull(result.getEstimatedAvailabilityAt());
    }
    private BookReservationRepository.QueuePositionProjection queuePosition(Long reservationId, int position) {
        return new QueuePositionRow(reservationId, position);
    }

    private record QueuePositionRow(Long reservationId, Integer queuePosition)
            implements BookReservationRepository.QueuePositionProjection {
        @Override public Long getReservationId() { return reservationId; }
        @Override public Integer getQueuePosition() { return queuePosition; }
    }

    private Book book(Long id, int available) {
        Book book = new Book();
        book.setId(id);
        book.setTotalCopies(2);
        book.setAvailableCopies(available);
        return book;
    }

    private Member member(Long id) {
        Member member = new Member();
        member.setId(id);
        member.setStatus(Member.MembershipStatus.ACTIVE);
        member.setMaxBooksAllowed(5);
        return member;
    }

    private BookReservation reservation(Long id, Book book, Member member, ReservationStatus status) {
        BookReservation reservation = new BookReservation();
        reservation.setId(id);
        reservation.setBook(book);
        reservation.setMember(member);
        reservation.setStatus(status);
        reservation.setCreatedAt(LocalDateTime.now().minusMinutes(id));
        return reservation;
    }
}
