package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.InventoryService;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(InventoryWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class InventoryWebControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private LibraryUserRepository libraryUserRepository;
    @MockBean private BookService bookService;
    @MockBean private InventoryService inventoryService;

    @Test
    void administratorCanViewMovementHistory() throws Exception {
        Book book = new Book();
        book.setId(1L);
        book.setTitle("Inventory book");
        book.setTotalCopies(4);
        book.setAvailableCopies(2);
        when(bookService.getBookById(1L)).thenReturn(book);
        when(inventoryService.getMovementHistory(eq(1L), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/books/1/inventory").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("books/inventory"))
                .andExpect(model().attribute("book", book))
                .andExpect(model().attributeExists("movements", "reasons", "pageSize"));
    }

    @Test
    void administratorCanRecordStockMovementWithAuthenticatedActor() throws Exception {
        mockMvc.perform(post("/books/1/inventory")
                        .param("quantityDelta", "3")
                        .param("reason", "PURCHASE")
                        .param("reference", "PO-77")
                        .with(user("librarian").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/books/1/inventory"));

        verify(inventoryService).adjustStock(1L, 3, InventoryMovement.Reason.PURCHASE,
                "librarian", "PO-77");
    }

    @Test
    void nonAdministratorCannotAdjustStock() throws Exception {
        mockMvc.perform(post("/books/1/inventory")
                        .param("quantityDelta", "-1")
                        .param("reason", "LOST")
                        .with(user("employee").roles("EMPLOYEE"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(inventoryService);
    }
}
