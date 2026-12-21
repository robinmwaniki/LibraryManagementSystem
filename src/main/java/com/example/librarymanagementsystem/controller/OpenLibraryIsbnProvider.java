package com.example.librarymanagementsystem.controller;

import org.springframework.web.client.RestClient;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class OpenLibraryIsbnProvider implements IsbnMetadataProvider {
    private static final Pattern YEAR = Pattern.compile("(?:^|\\D)((?:18|19|20)\\d{2})(?:\\D|$)");
    private static final int TITLE_LIMIT = 300, AUTHOR_LIMIT = 200, PUBLISHER_LIMIT = 200;
    private final RestClient client;
    OpenLibraryIsbnProvider(RestClient client) { this.client = client; }
    @Override
    public Optional<Map<String, Object>> lookup(String isbn) {
        Map<String, Object> book = client.get().uri("/isbn/{isbn}.json", isbn).retrieve().body(Map.class);
        return book == null || book.isEmpty() ? Optional.empty() : Optional.of(normalizeOpenLibraryBook(isbn, book));
    }
    private Map<String, Object> normalizeOpenLibraryBook(String isbn, Map<String, Object> book) {
        String author = lookupFirstAuthor(book);
        String publisher = IsbnMetadataFields.firstString(book.get("publishers"), PUBLISHER_LIMIT);
        String title = IsbnMetadataFields.bounded(book.get("title"), TITLE_LIMIT);
        String date = IsbnMetadataFields.bounded(book.get("publish_date"), 64);
        Matcher yearMatcher = YEAR.matcher(date);
        Object year = yearMatcher.find() ? Integer.valueOf(yearMatcher.group(1)) : "";
        return Map.of("isbn", isbn, "title", title, "author", author,
                "publisher", publisher, "publicationYear", year, "metadataSource", "Open Library");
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
            return authorData == null ? "" : IsbnMetadataFields.bounded(authorData.get("name"), AUTHOR_LIMIT);
        } catch (RuntimeException ignored) {
            return "";
        }
    }

}

final class IsbnMetadataFields {
    static String firstString(Object value, int maxLength) {
        if (value instanceof List<?> values && !values.isEmpty()) {
            return bounded(values.get(0), maxLength);
        }
        return "";
    }

    static String bounded(Object value, int maxLength) {
        if (!(value instanceof String text)) return "";
        String normalized = text.trim();
        return normalized.length() <= maxLength ? normalized : normalized.substring(0, maxLength);
    }

}
