package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.service.MemberService;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BorrowingWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class BorrowingWebControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private BorrowingService borrowingService;
    @MockBean private BookService bookService;
    @MockBean private MemberService memberService;
    @MockBean private LibrarySettingsService librarySettingsService;

    @Test
    void anonymousUsersCannotOpenBorrowingManagement() throws Exception {
        mockMvc.perform(get("/borrowings")).andExpect(status().isUnauthorized());
        verifyNoInteractions(borrowingService, bookService, memberService, librarySettingsService);
    }

    @Test
    void membersAndHrCannotOpenBorrowingManagementOrSubmitBorrowActions() throws Exception {
        for (var identity : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                user("member").roles("MEMBER"),
                user("hr").roles("HR")
        }) {
            mockMvc.perform(get("/borrowings").with(identity)).andExpect(status().isForbidden());
            mockMvc.perform(post("/borrowings/borrow").with(identity).with(csrf())
                            .param("bookId", "7").param("memberId", "9"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(borrowingService, bookService, memberService, librarySettingsService);
    }

    @Test
    void administratorsAndLibrariansCanOpenBorrowingManagement() throws Exception {
        when(borrowingService.searchBorrowings(isNull(), eq(false), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(borrowingService.countOverdueBorrowings()).thenReturn(0L);
        when(librarySettingsService.getSettings()).thenReturn(new LibrarySettings());

        mockMvc.perform(get("/borrowings").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(view().name("borrowings/list"));
        mockMvc.perform(get("/borrowings").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk()).andExpect(view().name("borrowings/list"));

        verify(borrowingService, times(2))
                .searchBorrowings(isNull(), eq(false), isNull(), isNull(), isNull(), any(Pageable.class));
        verify(borrowingService, times(2)).countOverdueBorrowings();
        verify(librarySettingsService, times(2)).getSettings();
        verifyNoMoreInteractions(borrowingService, librarySettingsService);
        verifyNoInteractions(bookService, memberService);
    }

    @Test
    void borrowingMutationRequiresCsrfAndIsAvailableToLibrarians() throws Exception {
        mockMvc.perform(post("/borrowings/borrow")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .param("bookId", "7").param("memberId", "9"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(borrowingService, bookService, memberService, librarySettingsService);

        when(borrowingService.borrowBook(7L, 9L)).thenReturn(new BorrowingRecord());
        mockMvc.perform(post("/borrowings/borrow")
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf())
                        .param("bookId", "7").param("memberId", "9"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/borrowings"));
        verify(borrowingService).borrowBook(7L, 9L);
    }
}
