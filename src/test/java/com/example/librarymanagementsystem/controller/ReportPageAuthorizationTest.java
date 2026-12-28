package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReportController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class ReportPageAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookRepository bookRepository;

    @MockBean
    private MemberRepository memberRepository;

    @MockBean
    private BorrowingRepository borrowingRepository;

    @MockBean
    private BorrowingService borrowingService;

    @MockBean
    private LibrarySettingsService librarySettingsService;

    @Test
    void anonymousUsersCannotAccessReportPage() throws Exception {
        mockMvc.perform(get("/reports"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository,
                borrowingService, librarySettingsService);
    }

    @Test
    void membersAndHrCannotAccessReportPage() throws Exception {
        mockMvc.perform(get("/reports").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reports").with(user("hr").roles("HR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository,
                borrowingService, librarySettingsService);
    }

    @Test
    void administratorsAndLibrariansCanAccessReportPage() throws Exception {
        when(borrowingRepository.findReportBorrowingsPage(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(borrowingRepository.findPopularBookAggregates(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(List.of());
        when(borrowingRepository.findActiveMemberAggregates(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(List.of());
        when(borrowingRepository.findMonthlyBorrowingAggregates(any(), any(), any(), any())).thenReturn(List.of());
        when(borrowingRepository.findMonthlyReturnAggregates(any(), any(), any())).thenReturn(List.of());
        when(borrowingRepository.findMonthlyOverdueAggregates(any(), any(), any())).thenReturn(List.of());
        when(borrowingRepository.countReportOverdueLoans(any(), any(), any())).thenReturn(0L);
        when(borrowingRepository.sumReportFines(any(), any(), any(), any())).thenReturn(0.0);
        when(bookRepository.count()).thenReturn(0L);
        when(bookRepository.sumTotalCopies()).thenReturn(0L);
        when(bookRepository.sumAvailableCopies()).thenReturn(0L);
        when(bookRepository.findDistinctCategories()).thenReturn(List.of());
        when(memberRepository.countByStatus(Member.MembershipStatus.ACTIVE)).thenReturn(0L);
        when(borrowingRepository.countByStatus(BorrowingRecord.BorrowStatus.BORROWED)).thenReturn(0L);
        when(librarySettingsService.getSettings()).thenReturn(new LibrarySettings());

        mockMvc.perform(get("/reports").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("reports"))
                .andExpect(model().attributeExists("records", "recordCount", "categories"));
        mockMvc.perform(get("/reports").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("reports"));

        verify(borrowingRepository, times(2)).findReportBorrowingsPage(
                any(), any(), any(), any(), any(Pageable.class));
    }
}
