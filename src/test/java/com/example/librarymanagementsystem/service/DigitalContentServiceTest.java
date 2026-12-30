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
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DigitalContentServiceTest {
    @Mock private DigitalTitleRepository titles;
    @Mock private ObjectProvider<DigitalContentStorage> storageProvider;
    @Mock private DigitalContentStorage storage;
    @Mock private AuditService audit;
    @Mock private DigitalContentScanner scanner;
    @Mock private DigitalLoanService digitalLoans;

    private DigitalContentService service() {
        return new DigitalContentService(titles, storageProvider, audit);
    }

    private DigitalContentService serviceWithLoans() {
        DigitalContentService service = service();
        service.setDigitalLoans(digitalLoans);
        return service;
    }

    private DigitalContentService serviceWithScanner() {
        DigitalContentService service = service();
        service.setScanner(scanner);
        return service;
    }

    @Test
    void uploadsPublicDomainPdfToPrivateStorageAndPersistsOnlyOpaqueObjectKey() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        byte[] pdf = "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf", pdf);

        service().upload(12L, file, "librarian");

        assertNotNull(title.getStorageKey());
        assertTrue(title.getStorageKey().startsWith("digital-titles/12/"));
        assertTrue(title.getStorageKey().endsWith(".pdf"));
        assertEquals("application/pdf", title.getStoredContentType());
        assertEquals((long) pdf.length, title.getStoredContentLength());
        verify(storage).put(eq(title.getStorageKey()), aryEq(pdf), eq("application/pdf"));
        verify(titles).save(title);
        verify(audit).record(eq("DIGITAL_CONTENT_UPLOADED"), eq("DIGITAL_TITLE"), eq(12L),
                eq("librarian"), contains("format=PDF"));
    }

    @Test
    void locksDigitalTitleBeforeReplacingStoredContent() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        byte[] pdf = "%PDF-1.7 locked replacement".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf", pdf);

        service().upload(12L, file);

        verify(titles).findByIdForUpdate(12L);
        verify(titles, never()).findById(12L);
        verify(storage).put(eq(title.getStorageKey()), aryEq(pdf), eq("application/pdf"));
        verify(titles).save(title);
    }

    @Test
    void acceptsWellFormedEpubWithRequiredContainerAndPackageDocument() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.EPUB);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        byte[] epub = validEpub();
        MockMultipartFile file = new MockMultipartFile("file", "book.epub", "application/epub+zip", epub);

        service().upload(12L, file);

        assertTrue(title.getStorageKey().endsWith(".epub"));
        assertEquals("application/epub+zip", title.getStoredContentType());
        assertEquals((long) epub.length, title.getStoredContentLength());
        verify(storage).put(eq(title.getStorageKey()), aryEq(epub), eq("application/epub+zip"));
        verify(titles).save(title);
    }

    @Test
    void rejectsEpubMissingContainerBeforeAccessingPrivateStorage() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.EPUB);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        byte[] epub = zipWithEntries(new String[][] {
                {"mimetype", "application/epub+zip"},
                {"OPS/content.opf", "<package/>"}
        });
        MockMultipartFile file = new MockMultipartFile("file", "broken.epub", "application/epub+zip", epub);

        assertThrows(IllegalArgumentException.class, () -> service().upload(12L, file));

        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void rejectsEpubEntriesThatEscapeTheirArchiveDirectory() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.EPUB);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        byte[] epub = zipWithEntries(new String[][] {
                {"mimetype", "application/epub+zip"},
                {"META-INF/container.xml", "<container><rootfile full-path=\"../outside.opf\"/></container>"},
                {"../outside.opf", "<package/>"}
        });
        MockMultipartFile file = new MockMultipartFile("file", "unsafe.epub", "application/epub+zip", epub);

        assertThrows(IllegalArgumentException.class, () -> service().upload(12L, file));

        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void removesSupersededPrivateObjectAfterSuccessfulContentReplacement() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/previous.pdf");
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        byte[] pdf = "%PDF-1.7 replacement".getBytes(StandardCharsets.US_ASCII);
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
        verify(audit).record(eq("DIGITAL_CONTENT_REPLACED"), eq("DIGITAL_TITLE"), eq(12L),
                eq("object=private,format=PDF"), eq("object=replaced,format=PDF"));
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void refusesFileUploadForLicensedTitleUntilLoanEntitlementsExist() {
        when(titles.findById(12L)).thenReturn(Optional.of(
                title(DigitalTitle.RightsStatus.LIBRARY_LICENSED, DigitalTitle.Format.PDF)));
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII));

        assertThrows(IllegalStateException.class, () -> service().upload(12L, file));

        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void rejectsPdfWithSpoofedExtensionAndMimeType() {
        when(titles.findById(12L)).thenReturn(Optional.of(
                title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF)));
        MockMultipartFile file = new MockMultipartFile("file", "fake.pdf", "application/pdf",
                "not a pdf".getBytes(StandardCharsets.UTF_8));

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
                "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII));

        assertThrows(IllegalStateException.class, () -> service().upload(12L, file));

        verify(titles, never()).save(any());
        verifyNoInteractions(storage);
    }

    @Test
    void scansUploadBeforeWritingItToPrivateStorage() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(scanner.scan(any(byte[].class))).thenReturn(new DigitalContentScanner.ScanResult(true, "OK"));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        byte[] pdf = "%PDF-1.7 clean".getBytes(StandardCharsets.US_ASCII);
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf", pdf);

        serviceWithScanner().upload(12L, file);

        org.mockito.InOrder order = inOrder(scanner, storage);
        order.verify(scanner).scan(aryEq(pdf));
        order.verify(storage).put(eq(title.getStorageKey()), aryEq(pdf), eq("application/pdf"));
        verify(titles).save(title);
    }

    @Test
    void rejectsInfectedUploadBeforePrivateStorageIsAccessed() {
        when(titles.findById(12L)).thenReturn(Optional.of(
                title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF)));
        when(scanner.scan(any(byte[].class))).thenReturn(new DigitalContentScanner.ScanResult(false, "Eicar-Test-Signature"));
        MockMultipartFile file = new MockMultipartFile("file", "infected.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII));

        assertThrows(IllegalArgumentException.class, () -> serviceWithScanner().upload(12L, file));

        verify(scanner).scan(any(byte[].class));
        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void blocksUploadWhenConfiguredScannerIsUnavailable() {
        when(titles.findById(12L)).thenReturn(Optional.of(
                title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF)));
        when(scanner.scan(any(byte[].class))).thenThrow(new IllegalStateException("scanner offline"));
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII));

        assertThrows(IllegalStateException.class, () -> serviceWithScanner().upload(12L, file));

        verify(scanner).scan(any(byte[].class));
        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void licensedContentRequiresAnActiveMemberLoan() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.LIBRARY_LICENSED, DigitalTitle.Format.PDF);
        title.setLoanPeriodDays(14); title.setMaxConcurrentReaders(2);
        title.setStorageKey("digital-titles/12/licensed.pdf");
        title.setStoredContentType("application/pdf"); title.setStoredContentLength(10L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        doThrow(new IllegalStateException("loan required")).when(digitalLoans).requireActiveLoan("reader", 12L);

        assertThrows(IllegalStateException.class, () -> serviceWithLoans().openForMember(12L, "reader"));
        verify(digitalLoans).requireActiveLoan("reader", 12L);
        verifyNoInteractions(storageProvider, storage, audit);
    }

    @Test
    void activeLoanAllowsLicensedContentStreaming() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.LIBRARY_LICENSED, DigitalTitle.Format.PDF);
        title.setLoanPeriodDays(14); title.setMaxConcurrentReaders(2);
        title.setStorageKey("digital-titles/12/licensed.pdf");
        title.setStoredContentType("application/pdf"); title.setStoredContentLength(10L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.open("digital-titles/12/licensed.pdf")).thenReturn(new ByteArrayInputStream(new byte[10]));

        DigitalContentService.Content content = serviceWithLoans().openForMember(12L, "reader");

        assertEquals(DigitalTitle.Format.PDF, content.format());
        verify(digitalLoans).requireActiveLoan("reader", 12L);
        verify(storage).open("digital-titles/12/licensed.pdf");
        verify(audit).record(eq("DIGITAL_CONTENT_ACCESSED"), eq("DIGITAL_TITLE"), eq(12L),
                eq("reader"), contains("format=PDF"));
    }

    @Test
    void rejectedRightsImmediatelyBlockPreviouslyLoanedDigitalContent() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.LIBRARY_LICENSED, DigitalTitle.Format.PDF);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.REJECTED);
        title.setLoanPeriodDays(14);
        title.setMaxConcurrentReaders(2);
        title.setStorageKey("digital-titles/12/licensed.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(10L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));

        assertThrows(IllegalStateException.class,
                () -> serviceWithLoans().openForMember(12L, "reader"));

        verifyNoInteractions(digitalLoans, storageProvider, storage, audit);
    }

    @Test
    void removesPrivateObjectAndClearsCatalogueReferenceWithAnAuditEvent() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/private.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(2048L);
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);

        service().remove(12L, "librarian");

        assertNull(title.getStorageKey());
        assertNull(title.getStoredContentType());
        assertNull(title.getStoredContentLength());
        verify(titles).save(title);
        verify(storage).delete("digital-titles/12/private.pdf");
        verify(audit).record(eq("DIGITAL_CONTENT_REMOVED"), eq("DIGITAL_TITLE"), eq(12L),
                eq("object=private,format=PDF"),
                eq("object=removed,format=PDF,requestedBy=librarian"));
    }

    @Test
    void canRemoveStoredContentFromAnArchivedTitle() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setActive(false);
        title.setStorageKey("digital-titles/12/archived.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(2048L);
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);

        service().remove(12L, "admin");

        assertNull(title.getStorageKey());
        verify(storage).delete("digital-titles/12/archived.pdf");
    }

    @Test
    void refusesFileRemovalWhenPrivateStorageIsUnavailable() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/private.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(2048L);
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(null);

        assertThrows(IllegalStateException.class, () -> service().remove(12L, "librarian"));

        assertEquals("digital-titles/12/private.pdf", title.getStorageKey());
        verify(titles, never()).save(any());
        verifyNoInteractions(audit, storage);
    }

    @Test
    void doesNotDeletePrivateObjectWhenDatabaseReferenceRemovalFails() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/private.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(2048L);
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        doThrow(new IllegalStateException("database write failed")).when(titles).save(title);

        assertThrows(IllegalStateException.class, () -> service().remove(12L, "librarian"));

        verify(storage, never()).delete(anyString());
        verifyNoInteractions(audit);
    }

    @Test
    void refusesToRemoveWhenNoPrivateObjectIsStored() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        when(titles.findByIdForUpdate(12L)).thenReturn(Optional.of(title));

        assertThrows(IllegalStateException.class, () -> service().remove(12L, "librarian"));

        verifyNoInteractions(storageProvider, storage, audit);
        verify(titles, never()).save(any());
    }

    @Test
    void refusesContentUntilAnAdministratorApprovesRightsEvidence() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII));
        assertThrows(IllegalStateException.class, () -> service().upload(12L, file));
        assertThrows(IllegalStateException.class, () -> service().openForMember(12L));
        verifyNoInteractions(storageProvider, storage, audit);
        verify(titles, never()).save(any());
    }

    @Test
    void streamsOnlyActivePublicDomainOrOpenAccessContent() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.OPEN_ACCESS, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(9L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.open("digital-titles/12/content.pdf"))
                .thenReturn(new ByteArrayInputStream("PDF data".getBytes(StandardCharsets.UTF_8)));

        DigitalContentService.Content result = service().openForMember(12L);

        assertEquals("application/pdf", result.responseType());
        assertEquals(9L, result.contentLength());
        assertEquals("PDF data", new String(result.stream().readAllBytes(), StandardCharsets.UTF_8));
        verify(audit).record(eq("DIGITAL_CONTENT_ACCESSED"), eq("DIGITAL_TITLE"), eq(12L),
                isNull(), contains("format=PDF"));
    }

    @Test
    void streamsVerifiedEpubThroughTheAuthenticatedReaderTransport() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.EPUB);
        title.setStorageKey("digital-titles/12/content.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(8L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.open("digital-titles/12/content.epub"))
                .thenReturn(new ByteArrayInputStream("EPUB data".getBytes(StandardCharsets.UTF_8)));

        DigitalContentService.Content result = service().openForMember(12L);

        assertEquals("application/epub+zip", result.responseType());
        assertEquals(8L, result.contentLength());
        assertEquals(DigitalTitle.Format.EPUB, result.format());
        assertEquals("EPUB data", new String(result.stream().readAllBytes(), StandardCharsets.UTF_8));
        verify(audit).record(eq("DIGITAL_CONTENT_ACCESSED"), eq("DIGITAL_TITLE"), eq(12L),
                isNull(), contains("format=EPUB"));
    }

    @Test
    void doesNotOpenPrivateContentWhenAccessAuditCannotBePersisted() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(8L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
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


    @Test
    void rejectsMalformedPackageXmlEvenWhenItContainsPackageText() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.EPUB);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        byte[] epub = zipWithEntries(new String[][] {
                {"mimetype", "application/epub+zip"},
                {"META-INF/container.xml", "<container><rootfile full-path=\"OPS/content.opf\"/></container>"},
                {"OPS/content.opf", "<package"},
                {"OPS/chapter.xhtml", "<html/>"}
        });
        MockMultipartFile file = new MockMultipartFile("file", "malformed.epub", "application/epub+zip", epub);

        assertThrows(IllegalArgumentException.class, () -> service().upload(12L, file));

        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void rejectsDoctypeAndExternalEntityDeclarationsInEpubMetadata() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.EPUB);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        byte[] epub = zipWithEntries(new String[][] {
                {"mimetype", "application/epub+zip"},
                {"META-INF/container.xml", "<!DOCTYPE container [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]><container><rootfile full-path=\"OPS/content.opf\"/></container>"},
                {"OPS/content.opf", "<package><metadata/><manifest/><spine/></package>"},
                {"OPS/chapter.xhtml", "<html/>"}
        });
        MockMultipartFile file = new MockMultipartFile("file", "xxe.epub", "application/epub+zip", epub);

        assertThrows(IllegalArgumentException.class, () -> service().upload(12L, file));

        verifyNoInteractions(storageProvider, storage);
        verify(titles, never()).save(any());
    }

    @Test
    void doesNotPersistTitleWhenPrivateStorageWriteFails() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        doThrow(new IllegalStateException("object storage unavailable"))
                .when(storage).put(anyString(), any(byte[].class), eq("application/pdf"));
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII));

        assertThrows(IllegalStateException.class, () -> service().upload(12L, file));

        assertNull(title.getStorageKey());
        assertNull(title.getStoredContentType());
        assertNull(title.getStoredContentLength());
        verify(storage).put(anyString(), any(byte[].class), eq("application/pdf"));
        verify(titles, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test
    void deletesUploadedObjectWhenDatabasePersistenceFails() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        doThrow(new IllegalStateException("database write failed")).when(titles).save(title);
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(StandardCharsets.US_ASCII));

        assertThrows(IllegalStateException.class, () -> service().upload(12L, file));

        org.mockito.ArgumentCaptor<String> key = org.mockito.ArgumentCaptor.forClass(String.class);
        verify(storage).put(key.capture(), any(byte[].class), eq("application/pdf"));
        verify(storage).delete(key.getValue());
        verify(titles).save(title);
        verifyNoInteractions(audit);
    }

    @Test
    void refusesToStreamContentWhenStoredMimeTypeDoesNotMatchTheCatalogueFormat() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(1024L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));

        assertThrows(IllegalStateException.class, () -> service().openForMember(12L));

        verifyNoInteractions(storageProvider, storage, audit);
    }

    @Test
    void refusesToStreamContentWithAnEmptyOrBlankStoredObjectReference() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("   ");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));

        assertThrows(IllegalStateException.class, () -> service().openForMember(12L));

        verifyNoInteractions(storageProvider, storage, audit);
    }

    @Test
    void refusesToStreamContentWithZeroOrNegativeStoredLength() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(0L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));

        assertThrows(IllegalStateException.class, () -> service().openForMember(12L));

        verifyNoInteractions(storageProvider, storage, audit);
    }

    @Test
    void streamsOnlyTheRequestedByteRangeAfterRightsAndLoanChecks() throws Exception {
        DigitalTitle title = title(DigitalTitle.RightsStatus.LIBRARY_LICENSED, DigitalTitle.Format.PDF);
        title.setLoanPeriodDays(14);
        title.setMaxConcurrentReaders(2);
        title.setStorageKey("digital-titles/12/licensed.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(100L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.openRange("digital-titles/12/licensed.pdf", 10L, 19L))
                .thenReturn(new ByteArrayInputStream(new byte[10]));

        DigitalContentService.Content result =
                serviceWithLoans().openForMember(12L, "reader", "bytes=10-19");

        assertTrue(result.partial());
        assertEquals(10L, result.rangeStart());
        assertEquals(19L, result.rangeEnd());
        assertEquals(100L, result.totalLength());
        assertEquals(10L, result.contentLength());
        assertEquals(10, result.stream().readAllBytes().length);
        verify(digitalLoans).requireActiveLoan("reader", 12L);
        verify(storage).openRange("digital-titles/12/licensed.pdf", 10L, 19L);
        verify(storage, never()).open(anyString());
        verify(audit).record(eq("DIGITAL_CONTENT_ACCESSED"), eq("DIGITAL_TITLE"), eq(12L),
                eq("reader"), contains("delivery=range"));
    }

    @Test
    void supportsSuffixByteRangesForTheLastBytesOfAFile() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(100L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));
        when(storageProvider.getIfAvailable()).thenReturn(storage);
        when(storage.openRange("digital-titles/12/content.pdf", 90L, 99L))
                .thenReturn(new ByteArrayInputStream(new byte[10]));

        DigitalContentService.Content result = service().openForMember(12L, "reader", "bytes=-10");

        assertEquals(90L, result.rangeStart());
        assertEquals(99L, result.rangeEnd());
        verify(storage).openRange("digital-titles/12/content.pdf", 90L, 99L);
    }

    @Test
    void rejectsUnsatisfiableAndMultipleByteRangesBeforeOpeningStorage() {
        DigitalTitle title = title(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.Format.PDF);
        title.setStorageKey("digital-titles/12/content.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(100L);
        when(titles.findById(12L)).thenReturn(Optional.of(title));

        var beyondEnd = assertThrows(DigitalContentService.InvalidByteRangeException.class,
                () -> service().openForMember(12L, "reader", "bytes=100-120"));
        assertEquals(100L, beyondEnd.getTotalLength());
        assertThrows(DigitalContentService.InvalidByteRangeException.class,
                () -> service().openForMember(12L, "reader", "bytes=0-10,20-30"));
        assertThrows(DigitalContentService.InvalidByteRangeException.class,
                () -> service().openForMember(12L, "reader", "bytes=20-10"));

        verifyNoInteractions(storageProvider, storage, audit);
    }

    private byte[] validEpub() throws Exception {
        return zipWithEntries(new String[][] {
                {"mimetype", "application/epub+zip"},
                {"META-INF/container.xml", "<?xml version=\"1.0\"?><container><rootfiles><rootfile full-path=\"OPS/content.opf\"/></rootfiles></container>"},
                {"OPS/content.opf", "<?xml version=\"1.0\"?><package version=\"3.0\"><metadata/><manifest/><spine/></package>"},
                {"OPS/chapter.xhtml", "<html><body>Chapter</body></html>"}
        });
    }

    private byte[] zipWithEntries(String[][] entries) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            for (int index = 0; index < entries.length; index++) {
                byte[] data = entries[index][1].getBytes(StandardCharsets.UTF_8);
                ZipEntry entry = new ZipEntry(entries[index][0]);
                if (index == 0) {
                    CRC32 crc = new CRC32();
                    crc.update(data);
                    entry.setMethod(ZipEntry.STORED);
                    entry.setSize(data.length);
                    entry.setCompressedSize(data.length);
                    entry.setCrc(crc.getValue());
                }
                zip.putNextEntry(entry);
                zip.write(data);
                zip.closeEntry();
            }
        }
        return output.toByteArray();
    }

    private DigitalTitle title(DigitalTitle.RightsStatus rights, DigitalTitle.Format format) {
        DigitalTitle title = new DigitalTitle();
        title.setId(12L);
        title.setTitle("Rights-cleared title");
        title.setAuthor("Author");
        title.setFormat(format);
        title.setRightsStatus(rights);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://rights.example.org/record/12");
        title.setActive(true);
        return title;
    }
}
