package com.example.librarymanagementsystem.catalogue;

import org.springframework.web.client.RestClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class OpenLibraryProvider implements ExternalBookProvider {
    private final RestClient client;
    public OpenLibraryProvider(RestClient client) { this.client = client; }
    @Override public String id() { return "open-library"; }

    @Override
    public List<ExternalBook> search(String query, int limit) {
        Map<?, ?> response = ExternalBookValues.map(client.get().uri(uri -> uri.path("/search.json")
                .queryParam("q", query).queryParam("limit", limit)
                .queryParam("fields", "key,title,author_name,isbn,first_publish_year,cover_i,ia")
                .build()).retrieve().body(Map.class));
        if (!(response.get("docs") instanceof List<?> docs)) return List.of();
        List<ExternalBook> results = new ArrayList<>();
        for (Object value : docs) {
            Map<?, ?> doc = ExternalBookValues.map(value);
            String title = ExternalBookValues.text(doc.get("title"), 300);
            if (title.isBlank()) continue;
            String key = ExternalBookValues.text(doc.get("key"), 120);
            String coverId = doc.get("cover_i") instanceof Number number ? number.toString() : "";
            String cover = coverId.matches("\\d{1,12}") ? "https://covers.openlibrary.org/b/id/" + coverId + "-M.jpg" : "";
            String workLink = key.matches("/works/OL[0-9]+W") ? "https://openlibrary.org" + key : "";
            results.add(new ExternalBook(id(), key, title,
                    ExternalBookValues.strings(doc.get("author_name"), 10, 200),
                    ExternalBookValues.strings(doc.get("isbn"), 10, 32), "",
                    cover, ExternalBookValues.year(doc.get("first_publish_year")),
                    ExternalBook.Access.METADATA_ONLY, "", workLink));
        }
        return List.copyOf(results);
    }
}
