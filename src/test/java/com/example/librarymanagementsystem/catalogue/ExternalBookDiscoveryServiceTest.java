package com.example.librarymanagementsystem.catalogue;

import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExternalBookDiscoveryServiceTest {
    @Test
    void searchesAllProvidersAndDeduplicatesMatchingTitleAndAuthorWhenIsbnIsAbsent() {
        ExternalBook google = new ExternalBook("google-books", "g1", "Clean Code",
                List.of("Robert Martin"), List.of(), "", "", 2008, ExternalBook.Access.PREVIEW, "", "");
        ExternalBook gutenberg = new ExternalBook("gutenberg", "g2", "Clean Code",
                List.of("Robert Martin"), List.of(), "", "", 2008, ExternalBook.Access.METADATA_ONLY, "", "");
        var service = new ExternalBookDiscoveryService(List.of(
                provider("google-books", google), provider("open-library", gutenberg),
                provider("gutenberg"), provider("internet-archive")));
        var result = service.search("clean code", 50);
        assertThat(result.books()).hasSize(1);
        assertThat(result.books().get(0).provider()).isEqualTo("google-books");
        assertThat(result.unavailableProviders()).isEmpty();
    }

    @Test
    void providerFailureDoesNotPreventOtherProvidersFromReturningResults() {
        ExternalBook book = new ExternalBook("gutenberg", "42", "Pride and Prejudice",
                List.of("Jane Austen"), List.of(), "", "", 1813,
                ExternalBook.Access.OPEN_ACCESS_CANDIDATE, "", "");
        var service = new ExternalBookDiscoveryService(List.of(
                new ExternalBookProvider() {
                    public String id() { return "google-books"; }
                    public List<ExternalBook> search(String query, int limit) { throw new IllegalStateException("provider unavailable"); }
                }, provider("gutenberg", book)));
        var result = service.search("pride", 5);
        assertThat(result.books()).containsExactly(book);
        assertThat(result.unavailableProviders()).containsExactly("google-books");
    }

    @Test
    void rejectsShortOrExcessivelyLongQueries() {
        var service = new ExternalBookDiscoveryService(List.of());
        assertThatThrownBy(() -> service.search("x", 5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.search("x".repeat(121), 5)).isInstanceOf(IllegalArgumentException.class);
    }

    private ExternalBookProvider provider(String id, ExternalBook... books) {
        return new ExternalBookProvider() {
            public String id() { return id; }
            public List<ExternalBook> search(String query, int limit) { return List.of(books); }
        };
    }
}
