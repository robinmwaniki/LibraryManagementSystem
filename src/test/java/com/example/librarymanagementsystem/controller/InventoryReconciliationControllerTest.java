package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.InventoryReconciliation;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.InventoryReconciliationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import java.util.List;
import org.mockito.ArgumentCaptor;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InventoryReconciliationController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class InventoryReconciliationControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private InventoryReconciliationService reconciliationService;
    @MockBean private BookService bookService;

    @Test
    void librarianCanViewReconciliationQueue() throws Exception {
        when(reconciliationService.findAll(any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/inventory/reconciliations")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("inventory/reconciliations"))
                .andExpect(model().attributeExists("reconciliations", "pageSize"));

        verify(reconciliationService).findAll(any(Pageable.class));
    }

    @Test
    void librarianCanOpenNewFormWithOptionalSelectedBook() throws Exception {
        Book book = new Book();
        book.setId(11L);
        when(bookService.getAllBooks()).thenReturn(List.of(book));
        when(bookService.getBookById(11L)).thenReturn(book);

        mockMvc.perform(get("/inventory/reconciliations/new").param("bookId", "11")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("inventory/reconciliation-form"))
                .andExpect(model().attribute("selectedBookId", 11L))
                .andExpect(model().attribute("selectedBook", book));

        verify(bookService).getAllBooks();
        verify(bookService).getBookById(11L);
    }

    @Test
    void reconciliationListClampsPageAndSizeInputs() throws Exception {
        when(reconciliationService.findAll(any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/inventory/reconciliations").param("page", "-8").param("size", "500")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(model().attribute("pageSize", 100));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(reconciliationService).findAll(pageable.capture());
        assertEquals(PageRequest.of(0, 100), pageable.getValue());
    }

    @Test
    void librarianCanSaveDraftAndSubmitForReview() throws Exception {
        InventoryReconciliation draft = new InventoryReconciliation();
        draft.setId(42L);
        when(reconciliationService.createDraft(11L, 5, "Monthly shelf count", "librarian")).thenReturn(draft);

        mockMvc.perform(post("/inventory/reconciliations").with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf()).param("bookId", "11").param("countedAvailable", "5")
                        .param("reason", "Monthly shelf count"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory/reconciliations/42"));

        mockMvc.perform(post("/inventory/reconciliations").with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf()).param("bookId", "11").param("countedAvailable", "5")
                        .param("reason", "Monthly shelf count").param("submitNow", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory/reconciliations/42"));

        verify(reconciliationService, times(2)).createDraft(11L, 5, "Monthly shelf count", "librarian");
        verify(reconciliationService).submit(42L, "librarian");
    }

    @Test
    void draftCreationFailureReturnsToSelectedBookFormWithError() throws Exception {
        when(reconciliationService.createDraft(11L, 5, "Monthly shelf count", "librarian"))
                .thenThrow(new IllegalArgumentException("Reason is required."));

        mockMvc.perform(post("/inventory/reconciliations").with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf()).param("bookId", "11").param("countedAvailable", "5")
                        .param("reason", "Monthly shelf count"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory/reconciliations/new?bookId=11"))
                .andExpect(flash().attribute("error", "Reason is required."));
    }

    @Test
    void librarianCanViewReconciliationDetailsAndSubmitDraft() throws Exception {
        InventoryReconciliation item = new InventoryReconciliation();
        item.setId(42L);
        Book book = new Book();
        book.setId(11L);
        book.setTitle("Reconciliation test title");
        book.setIsbn("9780000000001");
        item.setBook(book);
        item.setCreatedBy("librarian");
        when(reconciliationService.findById(42L)).thenReturn(item);
        when(reconciliationService.submit(42L, "librarian")).thenReturn(item);

        mockMvc.perform(get("/inventory/reconciliations/42")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("inventory/reconciliation-detail"))
                .andExpect(model().attribute("reconciliation", item));

        mockMvc.perform(post("/inventory/reconciliations/42/submit")
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory/reconciliations/42"));

        verify(reconciliationService).findById(42L);
        verify(reconciliationService).submit(42L, "librarian");
    }

    @Test
    void nonLibraryStaffCannotViewReconciliationQueue() throws Exception {
        mockMvc.perform(get("/inventory/reconciliations"))
                .andExpect(status().isUnauthorized());
        for (var identity : List.of(user("member").roles("MEMBER"),
                user("hr").roles("HR"), user("employee").roles("EMPLOYEE"))) {
            mockMvc.perform(get("/inventory/reconciliations").with(identity))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(reconciliationService, bookService);
    }

    @Test
    void librarianCannotApproveInventoryReconciliation() throws Exception {
        mockMvc.perform(post("/inventory/reconciliations/42/approve")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verify(reconciliationService, never()).approve(any(), any());
    }

    @Test
    void administratorCanApproveInventoryReconciliation() throws Exception {
        when(reconciliationService.approve(42L, "admin"))
                .thenReturn(new InventoryReconciliation());

        mockMvc.perform(post("/inventory/reconciliations/42/approve")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory/reconciliations/42"));

        verify(reconciliationService).approve(42L, "admin");
    }

    @Test
    void librarianCannotRejectInventoryReconciliation() throws Exception {
        mockMvc.perform(post("/inventory/reconciliations/42/reject")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf())
                        .param("reviewComment", "Count needs another review"))
                .andExpect(status().isForbidden());

        verify(reconciliationService, never()).reject(any(), any(), any());
    }

    @Test
    void administratorCanRejectInventoryReconciliationWithReviewComment() throws Exception {
        when(reconciliationService.reject(42L, "admin", "Count needs another review"))
                .thenReturn(new InventoryReconciliation());

        mockMvc.perform(post("/inventory/reconciliations/42/reject")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .param("reviewComment", "Count needs another review"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/inventory/reconciliations/42"));

        verify(reconciliationService).reject(42L, "admin", "Count needs another review");
    }
}
