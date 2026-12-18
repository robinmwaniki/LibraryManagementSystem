package com.example.librarymanagementsystem.model;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class BookCoverImageTest {
    @Test
    void derivesCoverUrlFromNormalizedIsbnOnFixedTrustedHost() {
        Book book = new Book();
        book.setIsbn("978-0-306-40615-7");

        assertEquals("https://covers.openlibrary.org/b/isbn/9780306406157-M.jpg?default=false",
                book.getCoverImageUrl());
    }

    @Test
    void doesNotBuildRemoteCoverUrlFromInvalidOrUntrustedIsbnValues() {
        Book book = new Book();
        book.setIsbn("https://evil.example/cover.jpg");
        assertNull(book.getCoverImageUrl());

        book.setIsbn("12345");
        assertNull(book.getCoverImageUrl());

        book.setIsbn(null);
        assertNull(book.getCoverImageUrl());
    }
}
