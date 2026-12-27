package com.example.librarymanagementsystem.catalogue;

import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
public class ExternalBookDiscoveryService {
    private final List<ExternalBookProvider> providers;
    public ExternalBookDiscoveryService(List<ExternalBookProvider> providers) { this.providers = List.copyOf(providers); }

    public DiscoveryResult search(String rawQuery, int requestedLimit) {
        String query = rawQuery == null ? "" : rawQuery.strip();
        if (query.length() < 2 || query.length() > 120) throw new IllegalArgumentException("Search query must contain 2 to 120 characters.");
        int limit = Math.max(1, Math.min(requestedLimit, 10));
        Map<String, ExternalBook> unique = new LinkedHashMap<>();
        List<String> unavailable = new ArrayList<>();
        for (ExternalBookProvider provider : providers) {
            try {
                for (ExternalBook book : provider.search(query, limit)) {
                    if (book == null || book.title().isBlank()) continue;
                    String key = deduplicationKey(book);
                    unique.putIfAbsent(key, book);
                }
            } catch (RuntimeException exception) {
                unavailable.add(provider.id());
            }
        }
        return new DiscoveryResult(query, List.copyOf(unique.values()), List.copyOf(unavailable));
    }

    private String deduplicationKey(ExternalBook book) {
        if (!book.isbns().isEmpty()) return "isbn:" + book.isbns().get(0).replaceAll("[^0-9Xx]", "").toUpperCase(Locale.ROOT);
        return ("title:" + book.title().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "")
                + "|author:" + (book.authors().isEmpty() ? "" : book.authors().get(0).toLowerCase(Locale.ROOT)));
    }

    public record DiscoveryResult(String query, List<ExternalBook> books, List<String> unavailableProviders) {}
}
