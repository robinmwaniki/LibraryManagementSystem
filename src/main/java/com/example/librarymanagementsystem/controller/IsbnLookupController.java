package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.IsbnValidator;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/isbn")
public class IsbnLookupController {
    private static final Pattern YEAR = Pattern.compile("(?:^|\\D)((?:18|19|20)\\d{2})(?:\\D|$)");
    private static final int TITLE_LIMIT = 300;
    private static final int AUTHOR_LIMIT = 200;
    private static final int PUBLISHER_LIMIT = 200;

    private final RestClient client;
    private final boolean enabled;
    private final Cache<String, Optional<Map<String, Object>>> cache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofHours(6))
            .build();

    @Autowired
    public IsbnLookupController(RestClient.Builder builder,
            @Value("${library.isbn.lookup.enabled:true}") boolean enabled,
            @Value("${library.isbn.lookup.base-url:https://openlibrary.org}") String baseUrl,
            @Value("${library.isbn.lookup.connect-timeout:3s}") Duration connectTimeout,
            @Value("${library.isbn.lookup.read-timeout:5s}") Duration readTimeout) {
        this(createClient(builder, baseUrl, connectTimeout, readTimeout), enabled);
    }

    private static RestClient createClient(RestClient.Builder builder, String baseUrl,
            Duration connectTimeout, Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    IsbnLookupController(RestClient client, boolean enabled) {
        this.client = client;
        this.enabled = enabled;
    }

    @GetMapping("/{rawIsbn}")
    public ResponseEntity<?> lookup(@PathVariable String rawIsbn) {
        if (!enabled) return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(Map.of("message", "ISBN lookup is disabled."));
        final String isbn;
        try {
            isbn = IsbnValidator.normalizeAndValidate(rawIsbn);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message", ex.getMessage()));
        }

        try {
            Optional<Map<String, Object>> cached = cache.get(isbn, key -> fetchBook(key));
            if (cached == null || cached.isEmpty()) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(cached.get());
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) return ResponseEntity.notFound().build();
            return providerUnavailable();
        } catch (RuntimeException ex) {
            return providerUnavailable();
        }
    }

    private Optional<Map<String, Object>> fetchBook(String isbn) {
        Map<String, Object> book = client.get().uri("/isbn/{isbn}.json", isbn)
                .retrieve().body(Map.class);
        if (book == null || book.isEmpty()) return Optional.empty();

        String author = lookupFirstAuthor(book);
        String publisher = firstString(book.get("publishers"), PUBLISHER_LIMIT);
        String title = bounded(book.get("title"), TITLE_LIMIT);
        String date = bounded(book.get("publish_date"), 64);
        Matcher yearMatcher = YEAR.matcher(date);
        Object year = yearMatcher.find() ? Integer.valueOf(yearMatcher.group(1)) : "";

        return Optional.of(Map.of("isbn", isbn, "title", title, "author", author,
                "publisher", publisher, "publicationYear", year));
    }

    private String lookupFirstAuthor(Map<String, Object> book) {
        Object authorsValue = book.get("authors");
        if (!(authorsValue instanceof List<?> authors) || authors.isEmpty()
                || !(authors.get(0) instanceof Map<?, ?> first)
                || !(first.get("key") instanceof String key)
                || !key.matches("/authors/[A-Za-z0-9]+")) return "";
        try {
            Map<String, Object> authorData = client.get().uri(key + ".json")
                    .retrieve().body(Map.class);
            return authorData == null ? "" : bounded(authorData.get("name"), AUTHOR_LIMIT);
        } catch (RuntimeException ignored) {
            // Author metadata is optional; preserve the book result when this secondary call fails.
            return "";
        }
    }

    private String firstString(Object value, int maxLength) {
        if (value instanceof List<?> values && !values.isEmpty()) {
            return bounded(values.get(0), maxLength);
        }
        return "";
    }

    private String bounded(Object value, int maxLength) {
        if (!(value instanceof String text)) return "";
        String normalized = text.trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength);
    }

    private ResponseEntity<Map<String, String>> providerUnavailable() {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("message", "ISBN metadata provider is temporarily unavailable."));
    }
}
