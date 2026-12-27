package com.example.librarymanagementsystem.catalogue;

import org.springframework.web.client.RestClient;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class InternetArchiveProvider implements ExternalBookProvider {
    private final RestClient client;
    public InternetArchiveProvider(RestClient client) { this.client = client; }
    @Override public String id() { return "internet-archive"; }

    @Override
    public List<ExternalBook> search(String query, int limit) {
        Map<?, ?> response = ExternalBookValues.map(client.get().uri(uri -> uri.path("/advancedsearch.php")
                .queryParam("q", query + " AND mediatype:texts")
                .queryParam("fl[]", "identifier").queryParam("fl[]", "title")
                .queryParam("fl[]", "creator").queryParam("fl[]", "year")
                .queryParam("rows", limit).queryParam("page", 1).queryParam("output", "json")
                .build()).retrieve().body(Map.class));
        Map<?, ?> docsContainer = ExternalBookValues.map(ExternalBookValues.map(response.get("response")).get("docs"));
        Object docsValue = docsContainer.get("docs");
        if (!(docsValue instanceof List<?> docs)) return List.of();
        List<ExternalBook> results = new ArrayList<>();
        for (Object value : docs) {
            Map<?, ?> doc = ExternalBookValues.map(value);
            String identifier = ExternalBookValues.text(doc.get("identifier"), 120);
            String title = ExternalBookValues.text(doc.get("title"), 300);
            if (identifier.isBlank() || title.isBlank() || !identifier.matches("[A-Za-z0-9._-]{1,120}")) continue;
            String details = "https://archive.org/details/" + identifier;
            results.add(new ExternalBook(id(), identifier, title,
                    doc.get("creator") instanceof List<?> creators
                            ? ExternalBookValues.strings(creators, 10, 200)
                            : doc.get("creator") == null ? List.of() : List.of(ExternalBookValues.text(doc.get("creator"), 200)),
                    List.of(), "", "https://archive.org/services/img/" + identifier,
                    ExternalBookValues.year(doc.get("year")), ExternalBook.Access.BORROWING_REQUIRED, "", details));
        }
        return List.copyOf(results);
    }
}
