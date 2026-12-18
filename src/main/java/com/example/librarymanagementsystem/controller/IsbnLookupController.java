package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.IsbnValidator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/isbn")
public class IsbnLookupController {
    private static final Pattern YEAR = Pattern.compile("(?:^|\\D)((?:18|19|20)\\d{2})(?:\\D|$)");
    private final RestClient client;
    private final boolean enabled;

    public IsbnLookupController(RestClient.Builder builder,
            @Value("${library.isbn.lookup.enabled:true}") boolean enabled,
            @Value("${library.isbn.lookup.base-url:https://openlibrary.org}") String baseUrl) {
        this.client = builder.baseUrl(baseUrl).build();
        this.enabled = enabled;
    }

    @GetMapping("/{rawIsbn}")
    public ResponseEntity<?> lookup(@PathVariable String rawIsbn) {
        if (!enabled) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("message", "ISBN lookup is disabled."));
        final String isbn;
        try { isbn = IsbnValidator.normalizeAndValidate(rawIsbn); }
        catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }
        try {
            Map<String, Object> book = client.get().uri("/isbn/{isbn}.json", isbn)
                    .retrieve().body(Map.class);
            if (book == null || book.isEmpty()) return ResponseEntity.notFound().build();
            String author = "";
            Object authorsValue = book.get("authors");
            if (authorsValue instanceof List<?> authors && !authors.isEmpty()
                    && authors.get(0) instanceof Map<?, ?> first
                    && first.get("key") instanceof String key
                    && key.matches("/authors/[A-Za-z0-9]+")) {
                Map<String, Object> authorData = client.get().uri(key + ".json")
                        .retrieve().body(Map.class);
                if (authorData != null && authorData.get("name") instanceof String name) author = name;
            }
            String publisher = "";
            Object publisherValue = book.get("publishers");
            if (publisherValue instanceof List<?> publishers && !publishers.isEmpty()
                    && publishers.get(0) instanceof String value) publisher = value;
            String title = book.get("title") instanceof String value ? value : "";
            String date = book.get("publish_date") instanceof String value ? value : "";
            Matcher yearMatcher = YEAR.matcher(date);
            Integer year = yearMatcher.find() ? Integer.valueOf(yearMatcher.group(1)) : null;
            return ResponseEntity.ok(Map.of("isbn", isbn, "title", title, "author", author,
                    "publisher", publisher, "publicationYear", year == null ? "" : year));
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) return ResponseEntity.notFound().build();
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("message", "ISBN metadata provider is temporarily unavailable."));
        } catch (RuntimeException ex) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body(Map.of("message", "ISBN metadata provider is temporarily unavailable."));
        }
    }
}
