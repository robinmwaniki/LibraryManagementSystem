package com.example.librarymanagementsystem.catalogue;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;

class ExternalBookDiscoveryServiceParallelTest {
    @Test
    void waitsForAllProvidersToStartBeforeAnyProviderReturns() throws Exception {
        CountDownLatch started = new CountDownLatch(4);
        List<ExternalBookProvider> providers = List.of("google-books", "open-library", "gutenberg", "internet-archive")
                .stream().map(id -> (ExternalBookProvider) new ExternalBookProvider() {
                    public String id() { return id; }
                    public List<ExternalBook> search(String query, int limit) {
                        started.countDown();
                        try {
                            if (!started.await(2, TimeUnit.SECONDS)) {
                                throw new IllegalStateException("Provider calls were not concurrent.");
                            }
                        } catch (InterruptedException exception) {
                            Thread.currentThread().interrupt();
                            throw new IllegalStateException("Provider call interrupted.", exception);
                        }
                        return List.of();
                    }
                }).toList();

        var result = new ExternalBookDiscoveryService(providers).search("distributed systems", 5);

        assertThat(result.unavailableProviders()).isEmpty();
        assertThat(started.getCount()).isZero();
    }

    @Test
    void reportsNullProviderResponseAsUnavailable() {
        ExternalBookProvider broken = new ExternalBookProvider() {
            public String id() { return "open-library"; }
            public List<ExternalBook> search(String query, int limit) { return null; }
        };
        ExternalBookProvider healthy = new ExternalBookProvider() {
            public String id() { return "gutenberg"; }
            public List<ExternalBook> search(String query, int limit) { return List.of(); }
        };

        var result = new ExternalBookDiscoveryService(List.of(broken, healthy)).search("classic novels", 5);

        assertThat(result.unavailableProviders()).containsExactly("open-library");
        assertThat(result.books()).isEmpty();
    }
}
