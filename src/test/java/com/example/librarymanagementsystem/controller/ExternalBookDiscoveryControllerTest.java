package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.catalogue.ExternalBookDiscoveryService;
import org.junit.jupiter.api.Test;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import org.springframework.http.HttpStatus;

class ExternalBookDiscoveryControllerTest {
    @Test
    void returnsCombinedProviderDiscoveryResults() {
        ExternalBookDiscoveryService service = mock(ExternalBookDiscoveryService.class);
        var expected = new ExternalBookDiscoveryService.DiscoveryResult("dune", List.of(), List.of("google-books"));
        when(service.search("dune", 8)).thenReturn(expected);
        var response = new ExternalBookDiscoveryController(service).search("dune", 8);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isEqualTo(expected);
    }

    @Test
    void rejectsInvalidSearchQueryWithBadRequest() {
        ExternalBookDiscoveryService service = mock(ExternalBookDiscoveryService.class);
        when(service.search("x", 8)).thenThrow(new IllegalArgumentException("Search query must contain 2 to 120 characters."));
        var response = new ExternalBookDiscoveryController(service).search("x", 8);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
