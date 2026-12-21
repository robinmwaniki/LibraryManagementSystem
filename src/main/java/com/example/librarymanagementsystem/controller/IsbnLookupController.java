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
            Optional<Map<String, Object>> primary = new OpenLibraryIsbnProvider(client).lookup(isbn);
            if (primary.isPresent()) return primary;
        } catch (RuntimeException ignored) {
            // A failed primary provider must not prevent the secondary from responding.
        }
        return new GoogleBooksIsbnProvider(googleBooksClient).lookup(isbn);
    }

    private ResponseEntity<Map<String, String>> providerUnavailable() {
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                .body(Map.of("message", "ISBN metadata providers are temporarily unavailable."));
    }
}
