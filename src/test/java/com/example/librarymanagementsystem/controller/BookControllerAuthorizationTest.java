package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.service.BookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(BookController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class BookControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookService bookService;

    @Test
    void anonymousUsersCannotReadOrModifyBooks() throws Exception {
        mockMvc.perform(get("/api/books")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/books/5")).andExpect(status().isUnauthorized());

        List<MockHttpServletRequestBuilder> writeRequests = List.of(
                post("/api/books").contentType(MediaType.APPLICATION_JSON).content("{}"),
                put("/api/books/5").contentType(MediaType.APPLICATION_JSON).content("{}"),
                delete("/api/books/5")
        );
        for (MockHttpServletRequestBuilder request : writeRequests) {
            mockMvc.perform(request.with(csrf())).andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(bookService);
    }

    @Test
    void membersAndHrCanReadBooksButCannotModifyCatalogue() throws Exception {
        when(bookService.getBookById(5L)).thenReturn(new Book());

        mockMvc.perform(get("/api/books/5").with(user("member").roles("MEMBER")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/books/5").with(user("hr").roles("HR")))
                .andExpect(status().isOk());

        List<MockHttpServletRequestBuilder> writeRequests = List.of(
                post("/api/books").contentType(MediaType.APPLICATION_JSON).content("{}"),
                put("/api/books/5").contentType(MediaType.APPLICATION_JSON).content("{}"),
                delete("/api/books/5")
        );
        for (MockHttpServletRequestBuilder request : writeRequests) {
            mockMvc.perform(request.with(user("member").roles("MEMBER")).with(csrf()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(request.with(user("hr").roles("HR")).with(csrf()))
                    .andExpect(status().isForbidden());
        }

        verify(bookService, times(2)).getBookById(5L);
        verifyNoMoreInteractions(bookService);
    }

    @Test
    void administratorsAndLibrariansCanReachCatalogueWriteRoutes() throws Exception {
        mockMvc.perform(post("/api/books").with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/books/5").with(user("librarian").roles("LIBRARIAN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(delete("/api/books/5").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isNoContent());

        verify(bookService).deleteBook(5L);
        verifyNoMoreInteractions(bookService);
    }
}
