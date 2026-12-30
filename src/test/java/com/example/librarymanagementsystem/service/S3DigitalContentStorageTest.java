package com.example.librarymanagementsystem.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class S3DigitalContentStorageTest {
    @Mock private S3Client s3;
    @Mock private ResponseInputStream<GetObjectResponse> response;

    @Test
    void requestsOnlyTheRequestedByteIntervalFromPrivateObjectStorage() {
        S3DigitalContentStorage storage = new S3DigitalContentStorage(s3, "private-library-content");
        when(s3.getObject(org.mockito.ArgumentMatchers.any(GetObjectRequest.class))).thenReturn(response);

        assertSame(response, storage.openRange("digital-titles/12/opaque.pdf", 128L, 255L));

        ArgumentCaptor<GetObjectRequest> request = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(s3).getObject(request.capture());
        assertEquals("private-library-content", request.getValue().bucket());
        assertEquals("digital-titles/12/opaque.pdf", request.getValue().key());
        assertEquals("bytes=128-255", request.getValue().range());
    }
}
