package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.FineLedgerService;
import com.example.librarymanagementsystem.service.LibraryUserService;
import com.example.librarymanagementsystem.service.MemberService;
import com.example.librarymanagementsystem.service.OverdueReminderService;
import com.example.librarymanagementsystem.service.ReservationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MemberPortalController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class MemberPortalPaginationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private LibraryUserService users;
    @MockBean private MemberService members;
    @MockBean private BorrowingRepository borrowings;
    @MockBean private BorrowingService borrowingService;
    @MockBean private ReservationService reservations;
    @MockBean private FineLedgerService fines;
    @MockBean private OverdueReminderService reminders;

    @Test
    void loanHistoryClampsExtremeAndNegativePageNumbers() throws Exception {
        Member member = new Member();
        member.setId(42L);
        when(users.requireActiveMemberForUsername("member-account")).thenReturn(member);
        when(borrowingService.searchMemberHistory(eq(42L), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(fines.outstandingForMember(42L)).thenReturn(java.math.BigDecimal.ZERO);
        when(fines.paymentHistoryForMember(eq(42L), any(Pageable.class))).thenReturn(Page.empty());
        when(fines.adjustmentHistoryForMember(eq(42L), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/member/loans").param("page", "2147483647")
                        .with(user("member-account").roles("MEMBER")))
                .andExpect(status().isOk());

        var pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(borrowingService).searchMemberHistory(eq(42L), isNull(), isNull(), isNull(), pageable.capture());
        org.junit.jupiter.api.Assertions.assertEquals(10_000, pageable.getValue().getPageNumber());

        reset(borrowingService);
        when(borrowingService.searchMemberHistory(eq(42L), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());
        mockMvc.perform(get("/member/loans").param("page", "-9")
                        .with(user("member-account").roles("MEMBER")))
                .andExpect(status().isOk());
        verify(borrowingService).searchMemberHistory(eq(42L), isNull(), isNull(), isNull(),
                argThat(value -> value.getPageNumber() == 0));
    }

    @Test
    void notificationHistoryClampsExtremePageNumbers() throws Exception {
        Member member = new Member();
        member.setId(42L);
        when(users.requireActiveMemberForUsername("member-account")).thenReturn(member);
        when(reminders.getMemberNotifications(eq(member), any(Pageable.class))).thenReturn(Page.empty());
        when(reminders.getMemberUnreadCount(member)).thenReturn(0L);

        mockMvc.perform(get("/member/notifications").param("page", "2147483647")
                        .with(user("member-account").roles("MEMBER")))
                .andExpect(status().isOk());

        verify(reminders).getMemberNotifications(eq(member),
                argThat(pageable -> pageable.getPageNumber() == 10_000 && pageable.getPageSize() == 20));
    }
}
