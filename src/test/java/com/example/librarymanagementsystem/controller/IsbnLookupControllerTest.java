package com.example.librarymanagementsystem.controller;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

class IsbnLookupControllerTest {

    private static final String ISBN = "9780134685991";
    private static final String BOOK_URL = "https://openlibrary.org/isbn/" + ISBN + ".json";
    private static final String AUTHOR_URL = "https://openlibrary.org/authors/OL123A.json";
    private static final String GOOGLE_URL = "https://www.googleapis.com/books/v1/volumes?q=isbn:" + ISBN + "&maxResults=1";

    @Test
    void disabledLookupDoesNotCallExternalProvider() {
        IsbnLookupController controller = controller(RestClient.builder(), false);
        assertThat(controller.lookup(ISBN).getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void invalidIsbnIsRejectedBeforeProviderCall() {
        IsbnLookupController controller = controller(RestClient.builder(), true);
        assertThat(controller.lookup("not-an-isbn").getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    @Test
    void successfulOpenLibraryLookupIsCachedAndDoesNotRepeatProviderRequests() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo(BOOK_URL)).andRespond(withSuccess("""
                {"title":"Effective Java","publishers":["Addison-Wesley"],
                 "publish_date":"2018","authors":[{"key":"/authors/OL123A"}]}
                """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(AUTHOR_URL))
                .andRespond(withSuccess("{\"name\":\"Joshua Bloch\"}", MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(builder.build(), true);

        Map<String, Object> first = (Map<String, Object>) controller.lookup(ISBN).getBody();
        Map<String, Object> second = (Map<String, Object>) controller.lookup(ISBN).getBody();

        assertThat(first).containsEntry("title", "Effective Java")
                .containsEntry("author", "Joshua Bloch")
                .containsEntry("publicationYear", 2018)
                .containsEntry("metadataSource", "Open Library");
        assertThat(second).isEqualTo(first);
        server.verify();
    }

    @Test
    void fallsBackToGoogleBooksWhenOpenLibraryHasNoRecord() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL)).andRespond(withSuccess("""
                {"totalItems":1,"items":[{"volumeInfo":{"title":"Effective Java",
                 "authors":["Joshua Bloch"],"publisher":"Addison-Wesley","publishedDate":"2018-01-06",
                 "previewLink":"https://books.google.com/books?id=example","accessViewStatus":"SAMPLE"}}]}
                """, MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(openBuilder.build(), googleBuilder.build(), true);

        Map<String, Object> result = (Map<String, Object>) controller.lookup(ISBN).getBody();

        assertThat(result).containsEntry("title", "Effective Java")
                .containsEntry("author", "Joshua Bloch")
                .containsEntry("publisher", "Addison-Wesley")
                .containsEntry("publicationYear", 2018)
                .containsEntry("metadataSource", "Google Books")
                .containsEntry("previewLink", "https://books.google.com/books?id=example")
                .containsEntry("accessViewStatus", "SAMPLE");
        openServer.verify();
        googleServer.verify();
    }

    @Test
    void usesGoogleBooksWhenOpenLibraryIsUnavailable() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL)).andRespond(withServerError());
        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL)).andRespond(withSuccess("""
                {"totalItems":1,"items":[{"volumeInfo":{"title":"Fallback title"}}]}
                """, MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(openBuilder.build(), googleBuilder.build(), true);

        assertThat(controller.lookup(ISBN).getStatusCode()).isEqualTo(HttpStatus.OK);
        openServer.verify();
        googleServer.verify();
    }

    @Test
    void optionalAuthorFailureDoesNotDiscardBookMetadata() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo(BOOK_URL)).andRespond(withSuccess("""
                {"title":"Effective Java","authors":[{"key":"/authors/OL123A"}]}
                """, MediaType.APPLICATION_JSON));
        server.expect(once(), requestTo(AUTHOR_URL)).andRespond(withServerError());
        IsbnLookupController controller = new IsbnLookupController(builder.build(), true);

        Map<String, Object> result = (Map<String, Object>) controller.lookup(ISBN).getBody();
        assertThat(result).containsEntry("title", "Effective Java").containsEntry("author", "");
        assertThat(controller.lookup(ISBN).getStatusCode()).isEqualTo(HttpStatus.OK);
        server.verify();
    }

    @Test
    void providerFieldsAreBoundedBeforeReturningMetadata() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        String longTitle = "T".repeat(350);
        server.expect(once(), requestTo(BOOK_URL))
                .andRespond(withSuccess("{\"title\":\"" + longTitle + "\"}", MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(builder.build(), true);
        Map<String, Object> result = (Map<String, Object>) controller.lookup(ISBN).getBody();
        assertThat(((String) result.get("title"))).hasSize(300);
        server.verify();
    }

    @Test
    void missingBookFromBothProvidersReturnsNotFound() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL))
                .andRespond(withSuccess("{\"totalItems\":0,\"items\":[]}", MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(openBuilder.build(), googleBuilder.build(), true);
        assertThat(controller.lookup(ISBN).getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
        openServer.verify();
        googleServer.verify();
    }

    @Test
    void providerFailureReturnsGatewayErrorWhenBothProvidersFail() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL)).andRespond(withServerError());
        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL)).andRespond(withServerError());
        IsbnLookupController controller = new IsbnLookupController(openBuilder.build(), googleBuilder.build(), true);
        assertThat(controller.lookup(ISBN).getStatusCode()).isEqualTo(HttpStatus.BAD_GATEWAY);
        openServer.verify();
        googleServer.verify();
    }

    @Test
    void malformedProviderFieldsBecomeEmptyValues() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(once(), requestTo(BOOK_URL))
                .andRespond(withSuccess("{\"title\":123,\"publishers\":[false]}", MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(builder.build(), true);
        Map<String, Object> result = (Map<String, Object>) controller.lookup(ISBN).getBody();
        assertThat(result).containsEntry("title", "").containsEntry("publisher", "");
        server.verify();
    }


    @Test
    void rejectsUnsafeGoogleBooksPreviewLinksAndUnknownAccessStatuses() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL)).andRespond(withSuccess("""
                {"totalItems":1,"items":[{"volumeInfo":{"title":"Untrusted link",
                 "previewLink":"https://attacker.example/redirect","accessViewStatus":"UNRECOGNIZED"}}]}
                """, MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(openBuilder.build(), googleBuilder.build(), true);

        Map<String, Object> result = (Map<String, Object>) controller.lookup(ISBN).getBody();

        assertThat(result).containsEntry("previewLink", "").containsEntry("accessViewStatus", "UNKNOWN");
        openServer.verify();
        googleServer.verify();
    }


    @Test
    void successfulGoogleBooksFallbackIsCachedAndDoesNotRepeatEitherProvider() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));

        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL)).andRespond(withSuccess("""
                {"totalItems":1,"items":[{"volumeInfo":{"title":"Fallback cached title",
                 "authors":["A. Author"],"publisher":"Example Press","publishedDate":"2024"}}]}
                """, MediaType.APPLICATION_JSON));

        IsbnLookupController controller = new IsbnLookupController(
                openBuilder.build(), googleBuilder.build(), true);

        Map<String, Object> first = (Map<String, Object>) controller.lookup(ISBN).getBody();
        Map<String, Object> second = (Map<String, Object>) controller.lookup(ISBN).getBody();

        assertThat(first).containsEntry("title", "Fallback cached title")
                .containsEntry("metadataSource", "Google Books");
        assertThat(second).isEqualTo(first);
        openServer.verify();
        googleServer.verify();
    }


    @Test
    void rejectsGoogleBooksLinksWithCredentialsUnexpectedPortsOrNonBookPaths() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL)).andRespond(withSuccess("""
                {"totalItems":1,"items":[{"volumeInfo":{"title":"Untrusted links",
                 "previewLink":"https://user@books.google.com/books?id=example",
                 "accessViewStatus":"SAMPLE"}}]}
                """, MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(openBuilder.build(), googleBuilder.build(), true);

        Map<String, Object> result = (Map<String, Object>) controller.lookup(ISBN).getBody();

        assertThat(result).containsEntry("previewLink", "");
        openServer.verify();
        googleServer.verify();
    }

    @Test
    void rejectsGoogleBooksPreviewLinksOnUnexpectedPortsAndPaths() {
        RestClient.Builder openBuilder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer openServer = MockRestServiceServer.bindTo(openBuilder).build();
        openServer.expect(once(), requestTo(BOOK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
        RestClient.Builder googleBuilder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer googleServer = MockRestServiceServer.bindTo(googleBuilder).build();
        googleServer.expect(once(), requestTo(GOOGLE_URL)).andRespond(withSuccess("""
                {"totalItems":1,"items":[{"volumeInfo":{"title":"Untrusted links",
                 "previewLink":"https://books.google.com:8443/books?id=example",
                 "accessViewStatus":"SAMPLE"}}]}
                """, MediaType.APPLICATION_JSON));
        IsbnLookupController controller = new IsbnLookupController(openBuilder.build(), googleBuilder.build(), true);

        Map<String, Object> result = (Map<String, Object>) controller.lookup(ISBN).getBody();

        assertThat(result).containsEntry("previewLink", "");
        openServer.verify();
        googleServer.verify();
    }

    private IsbnLookupController controller(RestClient.Builder builder, boolean enabled) {
        return new IsbnLookupController(builder.baseUrl("https://openlibrary.org").build(), enabled);
    }
}
