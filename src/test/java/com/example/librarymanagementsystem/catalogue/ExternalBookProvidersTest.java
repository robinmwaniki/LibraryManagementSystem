package com.example.librarymanagementsystem.catalogue;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.containsString;

class ExternalBookProvidersTest {
    @Test
    void googleBooksNormalizesMetadataAndRejectsUntrustedPreviewLinks() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://www.googleapis.com/books/v1");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString("/volumes?q=clean+code")))
                .andRespond(withSuccess("""
                    {"items":[{"id":"abc","volumeInfo":{"title":"Clean Code","authors":["Robert C. Martin"],
                    "industryIdentifiers":[{"type":"ISBN_13","identifier":"9780132350884"}],
                    "publishedDate":"2008-08-01","previewLink":"https://evil.example/book"}}]}
                    """, MediaType.APPLICATION_JSON));
        var books = new GoogleBooksProvider(builder.build()).search("clean code", 5);
        assertThat(books).hasSize(1);
        assertThat(books.get(0).title()).isEqualTo("Clean Code");
        assertThat(books.get(0).isbns()).contains("9780132350884");
        assertThat(books.get(0).previewUrl()).isEmpty();
        assertThat(books.get(0).access()).isEqualTo(ExternalBook.Access.METADATA_ONLY);
        server.verify();
    }

    @Test
    void openLibraryNormalizesSearchRecordsAndOnlyBuildsValidatedWorkLinks() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://openlibrary.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString("/search.json?q=1984")))
                .andRespond(withSuccess("""
                    {"docs":[{"key":"/works/OL123W","title":"Nineteen Eighty-Four",
                    "author_name":["George Orwell"],"isbn":["9780451524935"],"first_publish_year":1949,"cover_i":123}]}
                    """, MediaType.APPLICATION_JSON));
        var books = new OpenLibraryProvider(builder.build()).search("1984", 5);
        assertThat(books).hasSize(1);
        assertThat(books.get(0).authors()).contains("George Orwell");
        assertThat(books.get(0).publicationYear()).isEqualTo(1949);
        assertThat(books.get(0).readingUrl()).isEqualTo("https://openlibrary.org/works/OL123W");
        server.verify();
    }

    @Test
    void gutenbergReturnsOnlyTrustedEbookFormatLinks() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://gutendex.com");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString("/books/?search=pride")))
                .andRespond(withSuccess("""
                    {"results":[{"id":1342,"title":"Pride and Prejudice",
                    "authors":[{"name":"Jane Austen"}],
                    "formats":{"application/epub+zip":"https://www.gutenberg.org/ebooks/1342.epub",
                    "text/html":"https://attacker.example/read","image/jpeg":"https://www.gutenberg.org/cache/epub/1342/pg1342.cover.medium.jpg"}}]}
                    """, MediaType.APPLICATION_JSON));
        var books = new GutenbergProvider(builder.build()).search("pride", 5);
        assertThat(books).hasSize(1);
        assertThat(books.get(0).authors()).contains("Jane Austen");
        assertThat(books.get(0).readingUrl()).isEqualTo("https://www.gutenberg.org/ebooks/1342.epub");
        assertThat(books.get(0).access()).isEqualTo(ExternalBook.Access.OPEN_ACCESS_CANDIDATE);
        server.verify();
    }

    @Test
    void internetArchiveReturnsDetailsOnlyAndRejectsUnsafeIdentifiers() {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://archive.org");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(containsString("/advancedsearch.php?q=history")))
                .andRespond(withSuccess("""
                    {"response":{"docs":[{"identifier":"sample_book_1","title":"A History Book",
                    "creator":"A. Writer","year":"1920"},{"identifier":"../bad","title":"Bad record"}]}}
                    """, MediaType.APPLICATION_JSON));
        var books = new InternetArchiveProvider(builder.build()).search("history", 5);
        assertThat(books).hasSize(1);
        assertThat(books.get(0).readingUrl()).isEqualTo("https://archive.org/details/sample_book_1");
        assertThat(books.get(0).access()).isEqualTo(ExternalBook.Access.BORROWING_REQUIRED);
        server.verify();
    }
}
