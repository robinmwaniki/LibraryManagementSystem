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

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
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
class MemberPortalControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean private LibraryUserService users;
    @MockBean private MemberService members;
    @MockBean private BorrowingRepository borrowings;
    @MockBean private BorrowingService borrowingService;
    @MockBean private ReservationService reservations;
    @MockBean private FineLedgerService fines;
    @MockBean private OverdueReminderService reminders;

    @Test
    void onlyMembersCanOpenTheirLoanHistory() throws Exception {
        mockMvc.perform(get("/member/loans"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/member/loans").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/member/loans").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        verify(users, never()).requireActiveMemberForUsername(anyString());
        verifyNoInteractions(members, borrowings, borrowingService, reservations, fines, reminders);
    }

    @Test
    void memberLoanHistoryIsScopedToTheAuthenticatedMembersLinkedRecord() throws Exception {
        Member member = new Member();
        member.setId(42L);
        member.setStatus(Member.MembershipStatus.ACTIVE);
        when(users.requireActiveMemberForUsername("member-account")).thenReturn(member);
        when(borrowingService.searchMemberHistory(eq(42L), any(), any(), any(), any()))
                .thenReturn(Page.empty());
        when(fines.outstandingForMember(42L)).thenReturn(BigDecimal.ZERO);
        when(fines.paymentHistoryForMember(eq(42L), any(Pageable.class))).thenReturn(Page.empty());
        when(fines.adjustmentHistoryForMember(eq(42L), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/member/loans").with(user("member-account").roles("MEMBER")))
                .andExpect(status().isOk());

        verify(users).requireActiveMemberForUsername("member-account");
        verify(borrowingService).searchMemberHistory(eq(42L), isNull(), isNull(), isNull(), any(Pageable.class));
        verify(fines).outstandingForMember(42L);
        verify(fines).paymentHistoryForMember(eq(42L), any(Pageable.class));
        verify(fines).adjustmentHistoryForMember(eq(42L), any(Pageable.class));
        verifyNoInteractions(members, borrowings, reservations, reminders);
    }
}
