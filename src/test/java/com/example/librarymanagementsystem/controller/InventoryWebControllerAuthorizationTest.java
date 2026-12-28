package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.InventoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(InventoryWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class InventoryWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private BookService bookService;

    @MockBean
    private InventoryService inventoryService;

    @Test
    void anonymousVisitorsCannotViewInventoryMovementHistory() throws Exception {
        mockMvc.perform(get("/books/1/inventory"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bookService, inventoryService);
    }

    @Test
    void membersLibrariansAndHrUsersCannotViewInventoryMovementHistory() throws Exception {
        mockMvc.perform(get("/books/1/inventory")
                        .with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/books/1/inventory")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/books/1/inventory")
                        .with(user("hr-user").roles("HR_MANAGER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookService, inventoryService);
    }

    @Test
    void anonymousVisitorsCannotAdjustInventory() throws Exception {
        mockMvc.perform(post("/books/1/inventory")
                        .with(csrf())
                        .param("quantityDelta", "2")
                        .param("reason", "PURCHASE"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(bookService, inventoryService);
    }

    @Test
    void membersLibrariansAndHrUsersCannotAdjustInventory() throws Exception {
        mockMvc.perform(post("/books/1/inventory")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf())
                        .param("quantityDelta", "2")
                        .param("reason", "PURCHASE"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/books/1/inventory")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf())
                        .param("quantityDelta", "2")
                        .param("reason", "PURCHASE"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/books/1/inventory")
                        .with(user("hr-user").roles("HR_MANAGER"))
                        .with(csrf())
                        .param("quantityDelta", "2")
                        .param("reason", "PURCHASE"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(bookService, inventoryService);
    }
}
