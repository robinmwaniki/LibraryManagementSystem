package com.example.librarymanagementsystem.catalogue;

import org.springframework.stereotype.Service;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class ExternalBookDiscoveryService {
    private final List<ExternalBookProvider> providers;
    public ExternalBookDiscoveryService(List<ExternalBookProvider> providers) { this.providers = List.copyOf(providers); }

    public DiscoveryResult search(String rawQuery, int requestedLimit) {
        String query = rawQuery == null ? "" : rawQuery.strip();
        if (query.length() < 2 || query.length() > 120) throw new IllegalArgumentException("Search query must contain 2 to 120 characters.");
        int limit = Math.max(1, Math.min(requestedLimit, 10));

        List<ProviderResult> providerResults;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<CompletableFuture<ProviderResult>> searches = providers.stream()
                    .map(provider -> CompletableFuture.supplyAsync(() -> searchProvider(provider, query, limit), executor))
                    .toList();
            providerResults = searches.stream().map(CompletableFuture::join).toList();
        }

        Map<String, ExternalBook> unique = new LinkedHashMap<>();
        List<String> unavailable = new ArrayList<>();
        for (ProviderResult result : providerResults) {
            if (result.unavailable()) {
                unavailable.add(result.providerId());
                continue;
            }
            for (ExternalBook book : result.books()) {
                if (book == null || book.title() == null || book.title().isBlank()) continue;
                unique.putIfAbsent(deduplicationKey(book), book);
            }
        }
        return new DiscoveryResult(query, List.copyOf(unique.values()), List.copyOf(unavailable));
    }

    private ProviderResult searchProvider(ExternalBookProvider provider, String query, int limit) {
        try {
            List<ExternalBook> books = provider.search(query, limit);
            if (books == null) return new ProviderResult(provider.id(), List.of(), true);
            return new ProviderResult(provider.id(), books, false);
        } catch (RuntimeException exception) {
            return new ProviderResult(provider.id(), List.of(), true);
        }
    }

    private String deduplicationKey(ExternalBook book) {
        if (!book.isbns().isEmpty()) return "isbn:" + book.isbns().get(0).replaceAll("[^0-9Xx]", "").toUpperCase(Locale.ROOT);
        return ("title:" + book.title().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "")
                + "|author:" + (book.authors().isEmpty() ? "" : book.authors().get(0).toLowerCase(Locale.ROOT)));
    }

    private record ProviderResult(String providerId, List<ExternalBook> books, boolean unavailable) {}
    public record DiscoveryResult(String query, List<ExternalBook> books, List<String> unavailableProviders) {}
}
