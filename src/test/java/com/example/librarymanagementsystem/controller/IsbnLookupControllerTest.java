package com.example.librarymanagementsystem.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class IsbnLookupControllerTest {

    @Test
    void disabledLookupDoesNotCallExternalProvider() {
        IsbnLookupController controller = new IsbnLookupController(
                RestClient.builder(), false, "https://openlibrary.org",
                Duration.ofSeconds(1), Duration.ofSeconds(1));

        assertThat(controller.lookup("9780134685991").getStatusCode())
                .isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void invalidIsbnIsRejectedBeforeProviderCall() {
        IsbnLookupController controller = new IsbnLookupController(
                RestClient.builder(), true, "https://openlibrary.org",
                Duration.ofSeconds(1), Duration.ofSeconds(1));

        assertThat(controller.lookup("not-an-isbn").getStatusCode())
                .isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
