package com.example.librarymanagementsystem.controller;

import org.springframework.web.client.RestClient;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class GoogleBooksIsbnProvider implements IsbnMetadataProvider {
    private static final Pattern YEAR = Pattern.compile("(?:^|\\D)((?:18|19|20)\\d{2})(?:\\D|$)");
    private static final int TITLE_LIMIT = 300, AUTHOR_LIMIT = 200, PUBLISHER_LIMIT = 200;
    private final RestClient googleBooksClient;
    GoogleBooksIsbnProvider(RestClient client) { this.googleBooksClient = client; }
    @Override
    public Optional<Map<String, Object>> lookup(String isbn) { return fetchGoogleBook(isbn); }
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

        String title = IsbnMetadataFields.bounded(info.get("title"), TITLE_LIMIT);
        String author = IsbnMetadataFields.firstString(info.get("authors"), AUTHOR_LIMIT);
        String publisher = IsbnMetadataFields.bounded(info.get("publisher"), PUBLISHER_LIMIT);
        String publishedDate = IsbnMetadataFields.bounded(info.get("publishedDate"), 64);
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
            boolean trustedHost = host != null && (host.equalsIgnoreCase("books.google.com")
                    || host.equalsIgnoreCase("www.google.com"));
            boolean trustedPath = uri.getPath() != null && (uri.getPath().equals("/books") || uri.getPath().startsWith("/books/"));
            if ("https".equalsIgnoreCase(uri.getScheme()) && trustedHost && trustedPath
                    && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)) {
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

}
