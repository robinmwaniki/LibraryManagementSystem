package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.dto.BookDTO;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.repository.BookRepository;
import jakarta.validation.Validator;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PushbackReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Validates catalogue CSV uploads before import. Each accepted row is committed
 * through BookService in its own transaction so one bad row cannot roll back
 * unrelated successful rows.
 */
@Service
@RequiredArgsConstructor
public class BookImportService {
    public static final long MAX_FILE_BYTES = 5 * 1024 * 1024;
    public static final int MAX_ROWS = 5_000;
    private static final List<String> HEADERS = List.of(
            "isbn", "title", "author", "publisher", "publicationYear",
            "category", "totalCopies", "shelfLocation");

    private final BookRepository bookRepository;
    private final BookService bookService;
    private final AuditService auditService;
    private final Validator validator;

    public BookImportPreview preview(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Choose a non-empty CSV file.");
        }
        if (file.getSize() > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("CSV files must be 5 MB or smaller.");
        }

        List<RowDraft> drafts = new ArrayList<>();
        try (PushbackReader reader = utf8Reader(file);
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setIgnoreEmptyLines(true)
                     .setTrim(true)
                     .get()
                     .parse(reader)) {
            List<String> headers = parser.getHeaderNames();
            if (headers.size() != HEADERS.size() || !new HashSet<>(headers).equals(new HashSet<>(HEADERS))) {
                throw new IllegalArgumentException("CSV headers must be exactly: " + String.join(",", HEADERS));
            }

            Map<String, Integer> firstRowByIsbn = new HashMap<>();
            for (CSVRecord record : parser) {
                if (drafts.size() >= MAX_ROWS) {
                    throw new IllegalArgumentException("CSV files may contain at most " + MAX_ROWS + " data rows.");
                }
                int rowNumber = Math.toIntExact(record.getRecordNumber() + 1);
                List<String> errors = new ArrayList<>();
                if (!record.isConsistent()) {
                    errors.add("Expected " + HEADERS.size() + " columns but found " + record.size() + ".");
                    drafts.add(new RowDraft(rowNumber, null, errors, null, null));
                    continue;
                }

                BookDTO dto = new BookDTO();
                String isbn = value(record, "isbn");
                try {
                    isbn = IsbnValidator.normalizeAndValidate(isbn);
                    dto.setIsbn(isbn);
                } catch (IllegalArgumentException ex) {
                    errors.add(ex.getMessage());
                }
                dto.setTitle(value(record, "title"));
                dto.setAuthor(value(record, "author"));
                dto.setPublisher(blankToNull(value(record, "publisher")));
                dto.setCategory(value(record, "category"));
                dto.setShelfLocation(blankToNull(value(record, "shelfLocation")));

                String year = value(record, "publicationYear");
                if (!year.isBlank()) {
                    try {
                        int parsedYear = Integer.parseInt(year);
                        if (parsedYear < 1000 || parsedYear > java.time.Year.now().getValue() + 1) {
                            errors.add("Publication year must be between 1000 and next year.");
                        } else {
                            dto.setPublicationYear(parsedYear);
                        }
                    } catch (NumberFormatException ex) {
                        errors.add("Publication year must be a whole number.");
                    }
                }

                String copies = value(record, "totalCopies");
                try {
                    dto.setTotalCopies(Integer.valueOf(copies));
                } catch (NumberFormatException ex) {
                    errors.add("Total copies must be a whole number.");
                }

                validator.validate(dto).forEach(violation -> errors.add(violation.getMessage()));
                checkLength(dto.getTitle(), "Title", errors);
                checkLength(dto.getAuthor(), "Author", errors);
                checkLength(dto.getPublisher(), "Publisher", errors);
                checkLength(dto.getCategory(), "Category", errors);
                checkLength(dto.getShelfLocation(), "Shelf location", errors);

                Integer firstRow = null;
                if (dto.getIsbn() != null && errors.isEmpty()) {
                    firstRow = firstRowByIsbn.putIfAbsent(dto.getIsbn(), rowNumber);
                }
                drafts.add(new RowDraft(rowNumber, dto, errors, dto.getIsbn(), firstRow));
            }

            if (drafts.isEmpty()) {
                throw new IllegalArgumentException("The CSV contains a header but no data rows.");
            }
        } catch (IOException ex) {
            throw new IllegalArgumentException("The CSV could not be read. Check its encoding and quoting.", ex);
        }

        List<String> candidateIsbns = drafts.stream()
                .filter(draft -> draft.isbn() != null && draft.errors().isEmpty())
                .map(RowDraft::isbn).distinct().toList();
        Set<String> existingIsbns = candidateIsbns.isEmpty() ? Set.of()
                : bookRepository.findByIsbnIn(candidateIsbns).stream()
                        .map(Book::getIsbn).collect(java.util.stream.Collectors.toSet());

        List<BookImportRow> rows = drafts.stream().map(draft -> {
            boolean duplicateInFile = draft.firstOccurrenceRow() != null;
            boolean duplicateInCatalogue = draft.isbn() != null && existingIsbns.contains(draft.isbn());
            boolean duplicate = duplicateInFile || duplicateInCatalogue;
            String reason = duplicateInFile
                    ? "ISBN already appears on row " + draft.firstOccurrenceRow() + "."
                    : duplicateInCatalogue ? "ISBN already exists in the catalogue." : null;
            return new BookImportRow(draft.rowNumber(), draft.book(), List.copyOf(draft.errors()),
                    duplicate, reason);
        }).toList();

        return new BookImportPreview(UUID.randomUUID().toString(), rows);
    }

    public BookImportSummary importValidRows(BookImportPreview preview) {
        if (preview == null || preview.rows().isEmpty()) {
            throw new IllegalArgumentException("There is no validated import preview to process.");
        }
        int imported = 0;
        int skipped = 0;
        int failed = 0;
        List<String> failures = new ArrayList<>();

        for (BookImportRow row : preview.rows()) {
            if (!row.isValid()) {
                skipped++;
                continue;
            }
            try {
                bookService.addBook(row.book());
                imported++;
            } catch (RuntimeException ex) {
                failed++;
                String message = ex instanceof IllegalArgumentException && ex.getMessage() != null
                        ? ex.getMessage()
                        : "The row could not be saved because of a catalogue constraint or persistence error.";
                failures.add("Row " + row.rowNumber() + ": "
                        + (message.length() > 240 ? message.substring(0, 240) : message));
            }
        }

        auditService.record("IMPORT", "BOOK_CATALOGUE_IMPORT", preview.token(), null,
                "imported=" + imported + ", skipped=" + skipped + ", failed=" + failed);
        return new BookImportSummary(imported, skipped, failed, List.copyOf(failures));
    }

    private PushbackReader utf8Reader(MultipartFile file) throws IOException {
        PushbackReader reader = new PushbackReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8), 1);
        int first = reader.read();
        if (first != -1 && first != '\uFEFF') reader.unread(first);
        return reader;
    }

    private String value(CSVRecord record, String name) {
        String value = record.get(name);
        return value == null ? "" : value.trim();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private void checkLength(String value, String field, List<String> errors) {
        if (value != null && value.length() > 255) {
            errors.add(field + " must be 255 characters or fewer.");
        }
    }

    private record RowDraft(int rowNumber, BookDTO book, List<String> errors,
                            String isbn, Integer firstOccurrenceRow) {
    }
}
