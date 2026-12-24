package com.example.librarymanagementsystem.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.Assert;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

import java.net.URI;

@Configuration
public class DigitalContentStorageConfiguration {
    @Bean
    @ConditionalOnProperty(prefix = "library.digital.storage", name = "enabled", havingValue = "true")
    S3Client digitalContentS3Client(
            @Value("${library.digital.storage.region:}") String region,
            @Value("${library.digital.storage.endpoint:}") String endpoint,
            @Value("${library.digital.storage.access-key:}") String accessKey,
            @Value("${library.digital.storage.secret-key:}") String secretKey,
            @Value("${library.digital.storage.path-style:true}") boolean pathStyle) {
        Assert.hasText(region, "LIBRARY_DIGITAL_STORAGE_REGION is required when private digital storage is enabled.");
        Assert.hasText(accessKey, "LIBRARY_DIGITAL_STORAGE_ACCESS_KEY is required when private digital storage is enabled.");
        Assert.hasText(secretKey, "LIBRARY_DIGITAL_STORAGE_SECRET_KEY is required when private digital storage is enabled.");
        var builder = S3Client.builder()
                .region(Region.of(region))
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(pathStyle).build());
        if (endpoint != null && !endpoint.isBlank()) builder.endpointOverride(URI.create(endpoint));
        return builder.build();
    }
}
