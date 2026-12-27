package com.example.librarymanagementsystem.catalogue;

import org.springframework.web.client.RestClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class GoogleBooksProvider implements ExternalBookProvider {
    private final RestClient client;
    public GoogleBooksProvider(RestClient client) { this.client = client; }
    @Override public String id() { return "google-books"; }

    @Override
    public List<ExternalBook> search(String query, int limit) {
        Map<?, ?> response = ExternalBookValues.map(client.get().uri(uri -> uri.path("/volumes")
                .queryParam("q", query).queryParam("maxResults", limit).queryParam("printType", "books")
                .build()).retrieve().body(Map.class));
        if (!(response.get("items") instanceof List<?> items)) return List.of();
        List<ExternalBook> results = new ArrayList<>();
        for (Object item : items) {
            Map<?, ?> volume = ExternalBookValues.map(ExternalBookValues.map(item).get("volumeInfo"));
            if (volume.isEmpty()) continue;
            String title = ExternalBookValues.text(volume.get("title"), 300);
            if (title.isBlank()) continue;
            Map<?, ?> imageLinks = ExternalBookValues.map(volume.get("imageLinks"));
            Map<?, ?> accessInfo = ExternalBookValues.map(ExternalBookValues.map(item).get("accessInfo"));
            String preview = ExternalBookValues.safeHttpsLink(volume.get("previewLink"), "books.google.com", "www.google.com");
            String status = ExternalBookValues.text(accessInfo.get("viewability"), 40);
            ExternalBook.Access access = "ALL_PAGES".equals(status) ? ExternalBook.Access.OPEN_ACCESS_CANDIDATE
                    : preview.isBlank() ? ExternalBook.Access.METADATA_ONLY : ExternalBook.Access.PREVIEW;
            results.add(new ExternalBook(id(), ExternalBookValues.text(ExternalBookValues.map(item).get("id"), 120),
                    title, ExternalBookValues.strings(volume.get("authors"), 10, 200),
                    ExternalBookValues.strings(volume.get("industryIdentifiers") instanceof List<?> ids
                            ? ids.stream().map(ExternalBookValues::map).map(m -> m.get("identifier")).toList() : null, 10, 32),
                    ExternalBookValues.text(volume.get("description"), 4000),
                    ExternalBookValues.safeHttpsLink(imageLinks.get("thumbnail"), "books.google.com", "books.googleusercontent.com"),
                    ExternalBookValues.year(volume.get("publishedDate")), access, preview, preview));
        }
        return List.copyOf(results);
    }
}
