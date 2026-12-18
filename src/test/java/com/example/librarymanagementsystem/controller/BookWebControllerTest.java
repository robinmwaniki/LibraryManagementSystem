package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.BookImportService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.ui.ExtendedModelMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookWebControllerTest {
    @Mock private BookService bookService;


    @Test
    void displaysBookDetailsForCatalogueSelection() {
        Book book = new Book();
        book.setId(31L);
        book.setTitle("Clean Code");
        when(bookService.getBookById(31L)).thenReturn(book);

        ExtendedModelMap model = new ExtendedModelMap();
        BookWebController controller = new BookWebController(bookService, mock(BookImportService.class));

        assertEquals("books/detail", controller.showBookDetails(31L, model));
        assertSame(book, model.get("book"));
    }

    @Test
    void clampsPageAndSizeAndUsesAllowListedSortField() {
        when(bookService.searchBooks(anyString(), anyString(), anyBoolean(), any(Pageable.class)))
                .thenReturn(Page.empty());

        ExtendedModelMap model = new ExtendedModelMap();
        BookWebController controller = new BookWebController(bookService, mock(BookImportService.class));

        assertEquals("books/list", controller.listBooks("", "", false, "not-a-field", "asc", -4, 500, model));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(bookService).searchBooks(eq(""), eq(""), eq(false), pageable.capture());
        assertEquals(0, pageable.getValue().getPageNumber());
        assertEquals(100, pageable.getValue().getPageSize());
        assertEquals("createdAt", pageable.getValue().getSort().iterator().next().getProperty());
        assertEquals(100, model.getAttribute("pageSize"));
    }

    @Test
    void forwardsCombinedSearchCategoryAndAvailabilityFilters() {
        when(bookService.searchBooks(anyString(), anyString(), anyBoolean(), any(Pageable.class)))
                .thenReturn(Page.empty());

        ExtendedModelMap model = new ExtendedModelMap();
        BookWebController controller = new BookWebController(bookService, mock(BookImportService.class));

        assertEquals("books/list", controller.listBooks("clean code", "Technology", true,
                "title", "desc", 2, 20, model));

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(bookService).searchBooks(eq("clean code"), eq("Technology"), eq(true), pageable.capture());
        assertEquals(2, pageable.getValue().getPageNumber());
        assertEquals(20, pageable.getValue().getPageSize());
        assertEquals("title", pageable.getValue().getSort().iterator().next().getProperty());
        assertEquals("desc", model.getAttribute("direction"));
    }
}
