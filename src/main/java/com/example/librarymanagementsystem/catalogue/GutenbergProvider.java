package com.example.librarymanagementsystem.catalogue;

import org.springframework.web.client.RestClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class GutenbergProvider implements ExternalBookProvider {
    private final RestClient client;
    public GutenbergProvider(RestClient client) { this.client = client; }
    @Override public String id() { return "gutenberg"; }

    @Override
    public List<ExternalBook> search(String query, int limit) {
        Map<?, ?> response = ExternalBookValues.map(client.get().uri(uri -> uri.path("/books/")
                .queryParam("search", query).queryParam("page_size", limit).build())
                .retrieve().body(Map.class));
        if (!(response.get("results") instanceof List<?> books)) return List.of();
        List<ExternalBook> results = new ArrayList<>();
        for (Object value : books) {
            Map<?, ?> book = ExternalBookValues.map(value);
            String title = ExternalBookValues.text(book.get("title"), 300);
            if (title.isBlank()) continue;
            Map<?, ?> formats = ExternalBookValues.map(book.get("formats"));
            String epub = ExternalBookValues.safeHttpsLink(formats.get("application/epub+zip"),
                    "www.gutenberg.org", "gutenberg.org");
            String html = ExternalBookValues.safeHttpsLink(formats.get("text/html"),
                    "www.gutenberg.org", "gutenberg.org");
            String readLink = !epub.isBlank() ? epub : html;
            results.add(new ExternalBook(id(), String.valueOf(book.get("id")), title,
                    names(book.get("authors")), List.of(), "",
                    ExternalBookValues.safeHttpsLink(formats.get("image/jpeg"), "www.gutenberg.org", "gutenberg.org"),
                    null, readLink.isBlank() ? ExternalBook.Access.METADATA_ONLY : ExternalBook.Access.OPEN_ACCESS_CANDIDATE,
                    "", readLink));
        }
        return List.copyOf(results);
    }

    private List<String> names(Object value) {
        if (!(value instanceof List<?> authors)) return List.of();
        List<String> names = new ArrayList<>();
        for (Object author : authors) {
            String name = ExternalBookValues.text(ExternalBookValues.map(author).get("name"), 200);
            if (!name.isBlank() && names.size() < 10) names.add(name);
        }
        return List.copyOf(names);
    }
}
