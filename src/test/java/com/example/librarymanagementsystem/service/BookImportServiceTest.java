package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.service.BookImportPreview;
import com.example.librarymanagementsystem.service.BookImportService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookImportServiceTest {
    @Mock private BookRepository bookRepository;
    @Mock private BookService bookService;
    @Mock private AuditService auditService;

    private static Validator validator;
    private BookImportService service() {
        return new BookImportService(bookRepository, bookService, auditService, validator);
    }

    @BeforeAll
    static void createValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void previewIdentifiesValidRowsDuplicatesAndFieldErrors() {
        String csv = """
                isbn,title,author,publisher,publicationYear,category,totalCopies,shelfLocation
                9780306406157,Valid Book,Valid Author,Publisher,2020,Technology,3,A1
                9780306406157,Repeated Book,Another Author,,2021,Fiction,1,
                123,Invalid ISBN,Author,,2020,Fiction,1,
                9781861972712,Existing Book,Author,,2019,History,2,B2
                """;
        Book existing = new Book();
        existing.setIsbn("9781861972712");
        when(bookRepository.findByIsbnIn(anyCollection())).thenReturn(List.of(existing));

        BookImportPreview preview = service().preview(file(csv));

        assertEquals(4, preview.rows().size());
        assertEquals(1, preview.validCount());
        assertEquals(2, preview.duplicateCount());
        assertEquals(1, preview.invalidCount());
        assertTrue(preview.rows().get(0).isValid());
        assertTrue(preview.rows().get(1).duplicate());
        assertTrue(preview.rows().get(1).duplicateReason().contains("row 2"));
        assertTrue(preview.rows().get(2).errors().stream().anyMatch(message -> message.contains("ISBN")));
        assertTrue(preview.rows().get(3).duplicateReason().contains("catalogue"));
        assertEquals("9780306406157", preview.rows().get(0).book().getIsbn());
        verify(bookRepository).findByIsbnIn(anyCollection());
    }

    @Test
    void previewAcceptsUtf8BomAndRejectsUnexpectedHeaders() {
        String valid = "\uFEFFisbn,title,author,publisher,publicationYear,category,totalCopies,shelfLocation\n"
                + "9780306406157,Book,Author,,2020,Technology,1,A1";
        when(bookRepository.findByIsbnIn(anyCollection())).thenReturn(List.of());
        assertEquals(1, service().preview(file(valid)).validCount());

        String wrong = "title,isbn,author\nBook,9780306406157,Author";
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service().preview(file(wrong)));
        assertTrue(error.getMessage().contains("headers must be exactly"));
    }

    @Test
    void importCommitsRowsIndependentlyAndReportsPartialFailures() {
        String csv = """
                isbn,title,author,publisher,publicationYear,category,totalCopies,shelfLocation
                9780306406157,First Book,Author,,2020,Technology,1,A1
                9781861972712,Second Book,Author,,2020,Technology,1,A2
                9780131103627,Third Book,Author,,2020,Technology,1,A3
                """;
        when(bookRepository.findByIsbnIn(anyCollection())).thenReturn(List.of());
        AtomicInteger attempts = new AtomicInteger();
        when(bookService.addBook(any())).thenAnswer(invocation -> {
            if (attempts.incrementAndGet() == 2) throw new IllegalStateException("simulated database error");
            return new Book();
        });

        BookImportPreview preview = service().preview(file(csv));
        BookImportSummary summary = service().importValidRows(preview);

        assertEquals(2, summary.importedCount());
        assertEquals(0, summary.skippedCount());
        assertEquals(1, summary.failedCount());
        assertTrue(summary.failures().get(0).contains("Row 3"));
        verify(bookService, times(3)).addBook(any());
        verify(auditService).record(eq("IMPORT"), eq("BOOK_CATALOGUE_IMPORT"),
                eq(preview.token()), isNull(), contains("imported=2, skipped=0, failed=1"));
    }

    @Test
    void rejectsEmptyAndOversizedFilesBeforeParsing() {
        assertThrows(IllegalArgumentException.class, () -> service().preview(
                new MockMultipartFile("file", "empty.csv", "text/csv", new byte[0])));
        byte[] oversized = new byte[Math.toIntExact(BookImportService.MAX_FILE_BYTES + 1)];
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service().preview(
                new MockMultipartFile("file", "large.csv", "text/csv", oversized)))
                .getMessage().contains("5 MB"));
        verifyNoInteractions(bookRepository);
    }

    private MockMultipartFile file(String csv) {
        return new MockMultipartFile("file", "catalogue.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
    }
}
