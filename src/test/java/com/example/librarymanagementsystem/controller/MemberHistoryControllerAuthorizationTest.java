package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.FineLedgerService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MemberHistoryController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class MemberHistoryControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private BorrowingService borrowingService;
    @MockBean private MemberService memberService;
    @MockBean private FineLedgerService fines;
    @MockBean private LibrarySettingsService settings;

    @Test
    void anonymousAndNonStaffUsersCannotViewMemberHistory() throws Exception {
        mockMvc.perform(get("/members/42/history"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/members/42/history").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/members/42/history").with(user("hr").roles("HR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(borrowingService, memberService, fines, settings);
    }

    @Test
    void administratorsAndLibrariansCanViewMemberHistory() throws Exception {
        when(borrowingService.searchMemberHistory(eq(42L), isNull(), isNull(), isNull(), any()))
                .thenReturn(Page.empty());
        when(memberService.getMemberById(42L)).thenReturn(new Member());
        when(fines.outstandingForMember(42L)).thenReturn(BigDecimal.ZERO);
        when(settings.getSettings()).thenReturn(new LibrarySettings());

        mockMvc.perform(get("/members/42/history").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("members/history"));

        mockMvc.perform(get("/members/42/history").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("members/history"));

        verify(borrowingService, times(2))
                .searchMemberHistory(eq(42L), isNull(), isNull(), isNull(), any());
        verify(memberService, times(2)).getMemberById(42L);
        verify(fines, times(2)).outstandingForMember(42L);
        verify(settings, times(2)).getSettings();
    }
}
