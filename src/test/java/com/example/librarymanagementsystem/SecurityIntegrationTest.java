package com.example.librarymanagementsystem;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.service.LibraryUserService;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.InventoryReconciliation;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.InventoryReconciliationRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Exercises the real Spring Security filter chain with the isolated test profile.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private LibraryUserService libraryUserService;

    @Autowired
    private BookRepository bookRepository;

    @Autowired
    private InventoryReconciliationRepository inventoryReconciliationRepository;

    @Test
    void protectedBookApiRejectsAnonymousRequestsWithUnauthorizedStatus() throws Exception {
        mockMvc.perform(get("/api/books"))
                // API requests receive an HTTP Basic challenge rather than a browser form redirect.
                .andExpect(status().isUnauthorized());
    }

    @Test
    void configuredAdministratorCanAccessProtectedBookApi() throws Exception {
        mockMvc.perform(get("/api/books")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic("test-admin", "test-password"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON));
    }

    @Test
    void auditHistoryIsRestrictedToAdministrators() throws Exception {
        mockMvc.perform(get("/audit"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/audit")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic("test-admin", "test-password")))
                .andExpect(status().isOk())
                .andExpect(view().name("audit"));
    }


    @Test
    void librarianCanUseOperationalScreensButCannotAccessAdministrativeFunctions() throws Exception {
        String username = "librarian-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        libraryUserService.create(username, "a-strong-test-password", LibraryUser.Role.LIBRARIAN);
        var librarian = SecurityMockMvcRequestPostProcessors.httpBasic(username, "a-strong-test-password");

        mockMvc.perform(get("/api/books").with(librarian).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk());
        mockMvc.perform(get("/users").with(librarian)).andExpect(status().isForbidden());
        mockMvc.perform(get("/settings").with(librarian)).andExpect(status().isForbidden());
        mockMvc.perform(get("/audit").with(librarian)).andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/fines/1/adjustments").with(librarian))
                .andExpect(status().isForbidden());
    }


    @Test
    void librarianCanSubmitShelfCountButOnlyAdministratorCanApproveIt() throws Exception {
        String username = "reconcile-librarian-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        libraryUserService.create(username, "a-strong-test-password", LibraryUser.Role.LIBRARIAN);
        var librarian = SecurityMockMvcRequestPostProcessors.httpBasic(username, "a-strong-test-password");

        Book book = new Book();
        book.setTitle("Reconciliation Security Test");
        book.setAuthor("Library Test");
        book.setIsbn("978" + java.util.UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        book.setCategory("Testing");
        book.setTotalCopies(4);
        book.setAvailableCopies(4);
        book = bookRepository.saveAndFlush(book);
        Long bookId = book.getId();

        mockMvc.perform(get("/inventory/reconciliations").with(librarian))
                .andExpect(status().isOk())
                .andExpect(view().name("inventory/reconciliations"));

        mockMvc.perform(post("/inventory/reconciliations").with(librarian).with(csrf())
                        .param("bookId", bookId.toString())
                        .param("countedAvailable", "3")
                        .param("reason", "Physical shelf cycle count")
                        .param("submitNow", "true"))
                .andExpect(status().is3xxRedirection());

        InventoryReconciliation submitted = inventoryReconciliationRepository
                .findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, 10)).getContent().stream()
                .filter(item -> item.getBook().getId().equals(bookId))
                .findFirst().orElseThrow();

        mockMvc.perform(post("/inventory/reconciliations/{id}/approve", submitted.getId())
                        .with(librarian).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/inventory/reconciliations/{id}/approve", submitted.getId())
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic("test-admin", "test-password"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        Book adjusted = bookRepository.findById(bookId).orElseThrow();
        assertEquals(3, adjusted.getTotalCopies());
        assertEquals(3, adjusted.getAvailableCopies());
        assertEquals(InventoryReconciliation.Status.APPROVED,
                inventoryReconciliationRepository.findById(submitted.getId()).orElseThrow().getStatus());
    }

    @Test
    void disabledStaffAccountCannotAuthenticate() throws Exception {
        String username = "disabled-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        LibraryUser user = libraryUserService.create(username, "a-strong-test-password", LibraryUser.Role.LIBRARIAN);
        libraryUserService.setEnabled(user.getId(), false, "test-admin");

        mockMvc.perform(get("/api/books")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic(username, "a-strong-test-password")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void administratorCanOpenStaffAccountAdministration() throws Exception {
        mockMvc.perform(get("/users")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic("test-admin", "test-password")))
                .andExpect(status().isOk())
                .andExpect(view().name("users/list"));
    }

    @Test
    void healthEndpointIsPublicWithoutComponentDetails() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.components").doesNotExist());
    }

    @Test
    void metricsEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/prometheus")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic("test-admin", "test-password")))
                .andExpect(status().isOk());
    }
}
