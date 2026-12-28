package com.example.librarymanagementsystem.catalogue;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class ExternalBookDiscoveryConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "library.catalogue.providers.google-books", name = "enabled", havingValue = "true", matchIfMissing = true)
    GoogleBooksProvider googleBooksProvider(RestClient.Builder builder,
            @Value("${library.catalogue.providers.google-books.base-url:https://www.googleapis.com/books/v1}") String url,
            @Value("${library.catalogue.providers.connect-timeout:3s}") Duration connect,
            @Value("${library.catalogue.providers.read-timeout:5s}") Duration read) {
        return new GoogleBooksProvider(client(builder, url, connect, read));
    }

    @Bean
    @ConditionalOnProperty(prefix = "library.catalogue.providers.open-library", name = "enabled", havingValue = "true", matchIfMissing = true)
    OpenLibraryProvider openLibraryProvider(RestClient.Builder builder,
            @Value("${library.catalogue.providers.open-library.base-url:https://openlibrary.org}") String url,
            @Value("${library.catalogue.providers.connect-timeout:3s}") Duration connect,
            @Value("${library.catalogue.providers.read-timeout:5s}") Duration read) {
        return new OpenLibraryProvider(client(builder, url, connect, read));
    }

    @Bean
    @ConditionalOnProperty(prefix = "library.catalogue.providers.gutenberg", name = "enabled", havingValue = "true", matchIfMissing = true)
    GutenbergProvider gutenbergProvider(RestClient.Builder builder,
            @Value("${library.catalogue.providers.gutenberg.base-url:https://gutendex.com}") String url,
            @Value("${library.catalogue.providers.connect-timeout:3s}") Duration connect,
            @Value("${library.catalogue.providers.read-timeout:5s}") Duration read) {
        return new GutenbergProvider(client(builder, url, connect, read));
    }

    @Bean
    @ConditionalOnProperty(prefix = "library.catalogue.providers.internet-archive", name = "enabled", havingValue = "true", matchIfMissing = true)
    InternetArchiveProvider internetArchiveProvider(RestClient.Builder builder,
            @Value("${library.catalogue.providers.internet-archive.base-url:https://archive.org}") String url,
            @Value("${library.catalogue.providers.connect-timeout:3s}") Duration connect,
            @Value("${library.catalogue.providers.read-timeout:5s}") Duration read) {
        return new InternetArchiveProvider(client(builder, url, connect, read));
    }

    private RestClient client(RestClient.Builder builder, String baseUrl, Duration connect, Duration read) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(connect).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(read);
        return builder.clone().baseUrl(baseUrl).requestFactory(factory).build();
    }
}
