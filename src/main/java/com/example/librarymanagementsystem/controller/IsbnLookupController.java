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

import java.net.URI;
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
    private final RestClient googleBooksClient;
    private final boolean enabled;
    private final Cache<String, Optional<Map<String, Object>>> cache = Caffeine.newBuilder()
            .maximumSize(10_000)
            .expireAfterWrite(Duration.ofHours(6))
            .build();

    @Autowired
    public IsbnLookupController(RestClient.Builder builder,
            @Value("${library.isbn.lookup.enabled:true}") boolean enabled,
            @Value("${library.isbn.lookup.base-url:https://openlibrary.org}") String baseUrl,
            @Value("${library.isbn.lookup.google-books-base-url:https://www.googleapis.com/books/v1}") String googleBooksBaseUrl,
            @Value("${library.isbn.lookup.connect-timeout:3s}") Duration connectTimeout,
            @Value("${library.isbn.lookup.read-timeout:5s}") Duration readTimeout) {
        this(createClient(builder, baseUrl, connectTimeout, readTimeout),
                createClient(builder, googleBooksBaseUrl, connectTimeout, readTimeout), enabled);
    }

    private static RestClient createClient(RestClient.Builder builder, String baseUrl,
            Duration connectTimeout, Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return builder.clone().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    IsbnLookupController(RestClient client, boolean enabled) {
        this(client, RestClient.builder().baseUrl("https://www.googleapis.com/books/v1").build(), enabled);
    }

    IsbnLookupController(RestClient client, RestClient googleBooksClient, boolean enabled) {
        this.client = client;
        this.googleBooksClient = googleBooksClient;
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
            Optional<Map<String, Object>> cached = cache.get(isbn, this::fetchBook);
            if (cached == null || cached.isEmpty()) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(cached.get());
        } catch (RuntimeException ex) {
            return providerUnavailable();
        }
    }

    private Optional<Map<String, Object>> fetchBook(String isbn) {
        try {
            Map<String, Object> book = client.get().uri("/isbn/{isbn}.json", isbn)
                    .retrieve().body(Map.class);
            if (book != null && !book.isEmpty()) {
                return Optional.of(normalizeOpenLibraryBook(isbn, book));
            }
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == 404) return fetchGoogleBook(isbn);
            // A failed primary provider must not prevent the secondary provider from responding.
        } catch (RuntimeException ignored) {
            // Try the independent secondary provider below.
        }
        return fetchGoogleBook(isbn);
    }

    private Map<String, Object> normalizeOpenLibraryBook(String isbn, Map<String, Object> book) {
        String author = lookupFirstAuthor(book);
        String publisher = firstString(book.get("publishers"), PUBLISHER_LIMIT);
        String title = bounded(book.get("title"), TITLE_LIMIT);
        String date = bounded(book.get("publish_date"), 64);
        Matcher yearMatcher = YEAR.matcher(date);
        Object year = yearMatcher.find() ? Integer.valueOf(yearMatcher.group(1)) : "";
        return Map.of("isbn", isbn, "title", title, "author", author,
                "publisher", publisher, "publicationYear", year, "metadataSource", "Open Library");
    }

    private Optional<Map<String, Object>> fetchGoogleBook(String isbn) {
        Map<String, Object> response = googleBooksClient.get()
                .uri(uriBuilder -> uriBuilder.path("/volumes")
                        .queryParam("q", "isbn:" + isbn)
                        .queryParam("maxResults", 1)
                        .build())
                .retrieve().body(Map.class);
        if (response == null || !(response.get("items") instanceof List<?> items) || items.isEmpty()
                || !(items.get(0) instanceof Map<?, ?> item)
                || !(item.get("volumeInfo") instanceof Map<?, ?> info)) {
            return Optional.empty();
        }

        String title = bounded(info.get("title"), TITLE_LIMIT);
        String author = firstString(info.get("authors"), AUTHOR_LIMIT);
        String publisher = bounded(info.get("publisher"), PUBLISHER_LIMIT);
        String publishedDate = bounded(info.get("publishedDate"), 64);
        Matcher yearMatcher = YEAR.matcher(publishedDate);
        Object year = yearMatcher.find() ? Integer.valueOf(yearMatcher.group(1)) : "";
        String previewLink = safeGoogleBooksPreviewLink(info.get("previewLink"));
        String accessViewStatus = safeGoogleBooksAccessStatus(info.get("accessViewStatus"));
        return Optional.of(Map.of("isbn", isbn, "title", title, "author", author,
                "publisher", publisher, "publicationYear", year, "metadataSource", "Google Books",
                "previewLink", previewLink, "accessViewStatus", accessViewStatus));
    }

    private String safeGoogleBooksPreviewLink(Object value) {
        if (!(value instanceof String link) || link.length() > 2_048) return "";
        try {
            URI uri = URI.create(link);
            String host = uri.getHost();
            if ("https".equalsIgnoreCase(uri.getScheme())
                    && host != null && (host.equalsIgnoreCase("books.google.com")
                    || host.equalsIgnoreCase("www.google.com"))) {
                return uri.toASCIIString();
            }
        } catch (IllegalArgumentException ignored) {
            // Provider-supplied links are untrusted input.
        }
        return "";
    }

    private String safeGoogleBooksAccessStatus(Object value) {
        if (!(value instanceof String status)) return "UNKNOWN";
        return switch (status) {
            case "FULL_PUBLIC_DOMAIN", "FULL_PURCHASED", "SAMPLE", "NONE", "NO_EBOOK" -> status;
            default -> "UNKNOWN";
        };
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
                .body(Map.of("message", "ISBN metadata providers are temporarily unavailable."));
    }
}
