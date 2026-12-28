package com.example.librarymanagementsystem.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Guards the ISBN lookup boundary against correctly-shaped but invalid ISBNs.
 */
class IsbnLookupControllerValidationTest {

    @Test
    void rejectsInvalidIsbn13CheckDigitBeforeCallingMetadataProviders() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        IsbnLookupController controller = new IsbnLookupController(builder.build(), true);

        assertThat(controller.lookup("9780306406158").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        server.verify();
    }

    @Test
    void rejectsInvalidIsbn10CheckDigitBeforeCallingMetadataProviders() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        IsbnLookupController controller = new IsbnLookupController(builder.build(), true);

        assertThat(controller.lookup("0306406153").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        server.verify();
    }
}
