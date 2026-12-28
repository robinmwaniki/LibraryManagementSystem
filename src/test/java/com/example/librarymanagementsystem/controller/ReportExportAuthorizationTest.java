package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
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
class ReportExportAuthorizationTest {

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
    void anonymousUsersCannotExportOverdueBorrowingData() throws Exception {
        mockMvc.perform(get("/reports/overdue.csv"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository,
                borrowingService, librarySettingsService);
    }

    @Test
    void membersAndUnrelatedStaffCannotExportOverdueBorrowingData() throws Exception {
        mockMvc.perform(get("/reports/overdue.csv").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/reports/overdue.csv").with(user("hr").roles("HR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository,
                borrowingService, librarySettingsService);
    }

    @Test
    void administratorsAndLibrariansCanExportOverdueBorrowingData() throws Exception {
        when(borrowingService.getOverdueBorrowings()).thenReturn(List.of());

        mockMvc.perform(get("/reports/overdue.csv").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().string(org.hamcrest.Matchers.containsString(
                        "Borrowing ID,Book,Member,Email,Due Date,Fine")));

        mockMvc.perform(get("/reports/overdue.csv").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        verify(borrowingService, times(2)).getOverdueBorrowings();
        verifyNoInteractions(bookRepository, memberRepository, borrowingRepository, librarySettingsService);
    }
}
