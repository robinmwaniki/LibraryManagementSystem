package com.example.librarymanagementsystem.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.io.InputStream;

@Component
@ConditionalOnProperty(prefix = "library.digital.storage", name = "enabled", havingValue = "true")
public class S3DigitalContentStorage implements DigitalContentStorage {
    private final S3Client s3;
    private final String bucket;

    public S3DigitalContentStorage(S3Client s3,
            @Value("${library.digital.storage.bucket:}") String bucket) {
        this.s3 = s3;
        this.bucket = bucket;
        Assert.hasText(bucket, "LIBRARY_DIGITAL_STORAGE_BUCKET is required when private digital storage is enabled.");
    }

    @Override
    public void put(String key, byte[] content, String contentType) {
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key)
                .contentType(contentType).contentLength((long) content.length)
                .metadata(java.util.Map.of("access", "private")).build(), RequestBody.fromBytes(content));
    }

    @Override
    public InputStream open(String key) {
        ResponseInputStream<?> stream = s3.getObject(GetObjectRequest.builder().bucket(bucket).key(key).build());
        return stream;
    }

    @Override
    public InputStream openRange(String key, long start, long end) {
        ResponseInputStream<?> stream = s3.getObject(GetObjectRequest.builder().bucket(bucket).key(key)
                .range("bytes=" + start + "-" + end).build());
        return stream;
    }

    @Override
    public void delete(String key) {
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }
}
