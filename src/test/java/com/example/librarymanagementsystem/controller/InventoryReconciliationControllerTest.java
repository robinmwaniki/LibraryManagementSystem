package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.InventoryReconciliation;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.InventoryReconciliationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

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
    void nonLibraryStaffCannotViewReconciliationQueue() throws Exception {
        mockMvc.perform(get("/inventory/reconciliations")
                        .with(user("employee").roles("EMPLOYEE")))
                .andExpect(status().isForbidden());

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
