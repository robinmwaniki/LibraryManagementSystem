package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.BookImportService;
import com.example.librarymanagementsystem.service.BookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BookWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class BookWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookService bookService;

    @MockBean
    private BookImportService bookImportService;

    @Test
    void anonymousUsersCannotOpenStaffCataloguePagesOrActions() throws Exception {
        mockMvc.perform(get("/books/add")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/books/edit/5")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/books/import")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/books/delete/5").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(multipart("/books/import/preview")
                        .file(new MockMultipartFile("file", "books.csv", "text/csv", "isbn,title".getBytes()))
                        .with(csrf()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bookService, bookImportService);
    }

    @Test
    void membersAndHrCannotOpenStaffCataloguePagesOrChangeCatalogue() throws Exception {
        List<String> staffPages = List.of("/books/add", "/books/edit/5", "/books/import");
        for (String path : staffPages) {
            mockMvc.perform(get(path).with(user("member").roles("MEMBER")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(user("hr").roles("HR")))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(post("/books/delete/5").with(user("member").roles("MEMBER")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/books/delete/5").with(user("hr").roles("HR")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/books/import/preview")
                        .file(new MockMultipartFile("file", "books.csv", "text/csv", "isbn,title".getBytes()))
                        .with(user("member").roles("MEMBER")).with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookService, bookImportService);
    }

    @Test
    void administratorsAndLibrariansCanOpenStaffCataloguePages() throws Exception {
        when(bookService.getCategories()).thenReturn(List.of());

        mockMvc.perform(get("/books/add").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("books/add"));
        mockMvc.perform(get("/books/import").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("books/import"));

        verify(bookService).getCategories();
        verifyNoMoreInteractions(bookService);
        verifyNoInteractions(bookImportService);
    }

    @Test
    void stateChangingCatalogueRoutesRequireCsrf() throws Exception {
        mockMvc.perform(post("/books/delete/5").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookService, bookImportService);
    }
}
