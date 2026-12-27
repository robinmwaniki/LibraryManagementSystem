package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import static org.mockito.AdditionalMatchers.aryEq;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.ByteArrayInputStream;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DigitalContentServiceTest {
    @Mock private DigitalTitleRepository titles;
    @Mock private ObjectProvider<DigitalContentStorage> storageProvider;
    @Mock private DigitalContentStorage storage;
    @Mock private AuditService audit;

    private DigitalContentService service() {
        return new DigitalContentService(titles, storageProvider, audit);
    }

    @Test
    void uploadsPublicDomainPdfToPrivateStorageAndPersistsOnlyOpaqueObjectKey() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        byte[] pdf = "%PDF-1.7 sample".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf", pdf);

        service().upload(12L, file);

        assertNotNull(title.getStorageKey());
        assertTrue(title.getStorageKey().startsWith("digital-titles/12/"));
        assertTrue(title.getStorageKey().endsWith(".pdf"));
        assertEquals("application/pdf", title.getStoredContentType());
        assertEquals((long) pdf.length, title.getStoredContentLength());
        verify(storage).put(eq(title.getStorageKey()), aryEq(pdf), eq("application/pdf"));
        verify(titles).save(title);
        verify(audit).record(eq("DIGITAL_CONTENT_UPLOADED"), eq("DIGITAL_TITLE"), eq(12L),
                isNull(), contains("format=PDF"));
    }

    @Test
    void removesSupersededPrivateObjectAfterSuccessfulContentReplacement() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/previous.pdf");
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        byte[] pdf = "%PDF-1.7 replacement".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        MockMultipartFile file = new MockMultipartFile("file", "replacement.pdf", "application/pdf", pdf);

        TransactionSynchronizationManager.initSynchronization();
        try {
            service().upload(12L, file);

            assertNotEquals("digital-titles/12/previous.pdf", title.getStorageKey());
            verify(storage, never()).delete("digital-titles/12/previous.pdf");
            verify(storage).put(eq(title.getStorageKey()), aryEq(pdf), eq("application/pdf"));
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);
            verify(storage).delete("digital-titles/12/previous.pdf");
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void refusesFileUploadForLicensedTitleUntilLoanEntitlementsExist() {
        when(titles.findById(12L)).thenReturn(Optional.of(
                title(DigitalTitle.RightsStatus.LIBRARY_LICENSED, DigitalTitle.Format.PDF)));
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        assertThrows(IllegalStateException.class, () -> service().upload(12L, file));

        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void rejectsPdfWithSpoofedExtensionAndMimeType() {
        when(titles.findById(12L)).thenReturn(Optional.of(
                title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF)));
        MockMultipartFile file = new MockMultipartFile("file", "fake.pdf", "application/pdf",
                "not a pdf".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThrows(IllegalArgumentException.class, () -> service().upload(12L, file));

        verifyNoInteractions(storage);
        verify(titles, never()).save(any());
    }

    @Test
    void failsClosedWhenPrivateStorageIsNotConfigured() {
        when(titles.findById(12L)).thenReturn(Optional.of(
                title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF)));
        when(storageProvider.getIfAvailable()).thenReturn(null);
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        assertThrows(IllegalStateException.class, () -> service().upload(12L, file));

        verify(titles, never()).save(any());
        verifyNoInteractions(storage);
    }

    @Test
    void streamsOnlyActivePublicDomainOrOpenAccessContent() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.OPEN_ACCESS, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(8L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.open("digital-titles/12/content.pdf"))
                .thenReturn(new ByteArrayInputStream("PDF data".getBytes(java.nio.charset.StandardCharsets.UTF_8)));

        DigitalContentService.Content result = service().openForMember(12L);

        assertEquals("application/pdf", result.responseType());
        assertEquals(8L, result.contentLength());
        assertEquals("PDF data", new String(result.stream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8));
        verify(audit).record(eq("DIGITAL_CONTENT_ACCESSED"), eq("DIGITAL_TITLE"), eq(12L),
                isNull(), contains("format=PDF"));
    }

    @Test
    void doesNotOpenPrivateContentWhenAccessAuditCannotBePersisted() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(8L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        doThrow(new IllegalStateException("Audit storage unavailable"))
                .when(audit).record(eq("DIGITAL_CONTENT_ACCESSED"), eq("DIGITAL_TITLE"), eq(12L),
                        isNull(), contains("format=PDF"));

        assertThrows(IllegalStateException.class, () -> service().openForMember(12L));

        verify(audit).record(eq("DIGITAL_CONTENT_ACCESSED"), eq("DIGITAL_TITLE"), eq(12L),
                isNull(), contains("format=PDF"));
        verify(storage, never()).open(anyString());
    }

    @Test
    void refusesContentForArchivedTitle() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setActive(false);
        when(titles.findById(12L)).thenReturn(Optional.of(title));

        assertThrows(IllegalArgumentException.class, () -> service().openForMember(12L));

        verifyNoInteractions(storageProvider, storage);
    }

    private DigitalTitle title(DigitalTitle.RightsStatus rights, DigitalTitle.Format format) {
        DigitalTitle title = new DigitalTitle();
        title.setId(12L);
        title.setTitle("Rights-cleared title");
        title.setAuthor("Author");
        title.setFormat(format);
        title.setRightsStatus(rights);
        title.setRightsEvidenceUrl("https://rights.example.org/record/12");
        title.setActive(true);
        return title;
    }
}
