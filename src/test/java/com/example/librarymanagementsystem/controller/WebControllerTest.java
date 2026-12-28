package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.BookReservation;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.AuditLogRepository;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.BookReservationRepository;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebControllerTest {
    @Mock private BookRepository bookRepository;
    @Mock private MemberRepository memberRepository;
    @Mock private BorrowingRepository borrowingRepository;
    @Mock private BookReservationRepository reservationRepository;
    @Mock private AuditLogRepository auditLogRepository;

    @Test
    void publicHomeReturnsLandingPageWithoutQueryingPrivateLibraryData() {
        WebController controller = new WebController(bookRepository, memberRepository, borrowingRepository,
                reservationRepository, auditLogRepository);
        assertEquals("landing", controller.home());
        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository, reservationRepository, auditLogRepository);
    }

    @Test
    void dashboardProvidesOperationalMetricsAndRecentActivity() {
        when(bookRepository.count()).thenReturn(12L);
        when(bookRepository.sumTotalCopies()).thenReturn(30L);
        when(bookRepository.sumAvailableCopies()).thenReturn(18L);
        when(memberRepository.countByStatus(Member.MembershipStatus.ACTIVE)).thenReturn(7L);
        when(borrowingRepository.countByStatus(BorrowingRecord.BorrowStatus.BORROWED)).thenReturn(5L);
        when(borrowingRepository.countOverdueBorrowings()).thenReturn(2L);
        when(reservationRepository.countByStatus(BookReservation.ReservationStatus.WAITING)).thenReturn(3L);
        when(reservationRepository.countByStatus(BookReservation.ReservationStatus.READY)).thenReturn(1L);
        when(bookRepository.findTop5ByOrderByCreatedAtDesc()).thenReturn(List.of(new Book()));
        when(auditLogRepository.findTop8ByOrderByOccurredAtDescIdDesc()).thenReturn(List.of());

        ExtendedModelMap model = new ExtendedModelMap();
        WebController controller = new WebController(bookRepository, memberRepository, borrowingRepository,
                reservationRepository, auditLogRepository);

        assertEquals("index", controller.dashboard(model));
        @SuppressWarnings("unchecked")
        var stats = (java.util.Map<String, Object>) model.getAttribute("stats");
        assertEquals(3L, stats.get("waitingReservations"));
        assertEquals(1L, stats.get("readyReservations"));
        assertEquals(2L, stats.get("overdueBorrowings"));
        assertEquals(List.of(), model.getAttribute("recentActivity"));
        verify(auditLogRepository).findTop8ByOrderByOccurredAtDescIdDesc();
    }
}