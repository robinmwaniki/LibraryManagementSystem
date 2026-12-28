package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.BookReservation;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.AuditLogRepository;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.BookReservationRepository;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(WebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DashboardWebRouteAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookRepository bookRepository;

    @MockBean
    private MemberRepository memberRepository;

    @MockBean
    private BorrowingRepository borrowingRepository;

    @MockBean
    private BookReservationRepository reservationRepository;

    @MockBean
    private AuditLogRepository auditLogRepository;

    @Test
    void anonymousUsersCannotAccessStaffDashboard() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository,
                reservationRepository, auditLogRepository);
    }

    @Test
    void membersAndUnrelatedStaffCannotAccessStaffDashboard() throws Exception {
        mockMvc.perform(get("/dashboard").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/dashboard").with(user("hr").roles("HR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository,
                reservationRepository, auditLogRepository);
    }

    @Test
    void administratorsAndLibrariansCanAccessStaffDashboard() throws Exception {
        when(bookRepository.count()).thenReturn(12L);
        when(bookRepository.sumTotalCopies()).thenReturn(30L);
        when(bookRepository.sumAvailableCopies()).thenReturn(18L);
        when(memberRepository.countByStatus(Member.MembershipStatus.ACTIVE)).thenReturn(7L);
        when(borrowingRepository.countByStatus(BorrowingRecord.BorrowStatus.BORROWED)).thenReturn(5L);
        when(borrowingRepository.countOverdueBorrowings()).thenReturn(2L);
        when(reservationRepository.countByStatus(BookReservation.ReservationStatus.WAITING)).thenReturn(3L);
        when(reservationRepository.countByStatus(BookReservation.ReservationStatus.READY)).thenReturn(1L);
        when(bookRepository.findTop5ByOrderByCreatedAtDesc()).thenReturn(List.of());
        when(auditLogRepository.findTop8ByOrderByOccurredAtDescIdDesc()).thenReturn(List.of());

        mockMvc.perform(get("/dashboard").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));
        mockMvc.perform(get("/dashboard").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("index"));

        verify(bookRepository, times(2)).count();
        verify(auditLogRepository, times(2)).findTop8ByOrderByOccurredAtDescIdDesc();
    }
}
