package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.dto.DigitalTitleRequest;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.PageRequest;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DigitalTitleServiceTest {
    @Mock private DigitalTitleRepository digitalTitles;
    @Mock private BookRepository books;
    @Mock private AuditService audit;
    @InjectMocks private DigitalTitleService service;

    @Test
    void publicDiscoveryPassesOnlyApprovedOpenRightsStatusesToRepository() {
        Page<DigitalTitle> expected = Page.empty();
        Pageable pageable = PageRequest.of(0, 12);
        when(digitalTitles.searchPubliclyDiscoverable("open", DigitalTitle.RightsReviewStatus.APPROVED,
                DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.RightsStatus.OPEN_ACCESS, pageable))
                .thenReturn(expected);

        assertSame(expected, service.searchPubliclyDiscoverable("  open  ", pageable));

        verify(digitalTitles).searchPubliclyDiscoverable("open", DigitalTitle.RightsReviewStatus.APPROVED,
                DigitalTitle.RightsStatus.PUBLIC_DOMAIN, DigitalTitle.RightsStatus.OPEN_ACCESS, pageable);
    }

    @Test
    void createsMetadataOnlyPublicDomainPdfTitle() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        when(digitalTitles.save(any(DigitalTitle.class))).thenAnswer(invocation -> invocation.getArgument(0));
        DigitalTitle created = service.create(request);
        assertEquals("Open Library Example", created.getTitle());
        assertEquals(DigitalTitle.Format.PDF, created.getFormat());
        assertEquals(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, created.getRightsStatus());
        assertTrue(created.isActive());
        assertEquals(DigitalTitle.RightsReviewStatus.PENDING, created.getRightsReviewStatus());
        verify(digitalTitles).save(any(DigitalTitle.class));
        verify(audit).record(eq("DIGITAL_TITLE_CREATED"), eq("DIGITAL_TITLE"), isNull(), isNull(),
                contains("rights=PUBLIC_DOMAIN"));
    }

    @Test
    void changingRightsEvidenceResetsPreviousApproval() {
        DigitalTitle existing = new DigitalTitle();
        existing.setId(21L);
        existing.setTitle("Open Library Example");
        existing.setAuthor("Author");
        existing.setFormat(DigitalTitle.Format.PDF);
        existing.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        existing.setRightsEvidenceUrl("https://rights.example.org/old");
        existing.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        when(digitalTitles.findByIdForUpdate(21L)).thenReturn(java.util.Optional.of(existing));
        when(digitalTitles.save(existing)).thenReturn(existing);
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setRightsEvidenceUrl("https://rights.example.org/new");

        DigitalTitle updated = service.update(21L, request);

        assertEquals(DigitalTitle.RightsReviewStatus.PENDING, updated.getRightsReviewStatus());
        assertNull(updated.getRightsReviewedBy());
        assertNull(updated.getRightsReviewedAt());
        assertNull(updated.getRightsReviewNotes());
        verify(audit).record(eq("DIGITAL_RIGHTS_METADATA_CHANGED"), eq("DIGITAL_TITLE"), eq(21L),
                contains("evidence=rights.example.org"), contains("reviewStatus=PENDING"));
    }

    @Test
    void titleMetadataChangeIsAuditedAndRequiresRightsReapproval() {
        DigitalTitle existing = new DigitalTitle();
        existing.setId(22L);
        existing.setTitle("Old title");
        existing.setAuthor("Author");
        existing.setFormat(DigitalTitle.Format.PDF);
        existing.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        existing.setRightsEvidenceUrl("https://rights.example.org/record/22");
        existing.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        when(digitalTitles.findByIdForUpdate(22L)).thenReturn(java.util.Optional.of(existing));
        when(digitalTitles.save(existing)).thenReturn(existing);
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setTitle("Updated title");

        DigitalTitle updated = service.update(22L, request);

        assertEquals(DigitalTitle.RightsReviewStatus.PENDING, updated.getRightsReviewStatus());
        verify(audit).record(eq("DIGITAL_RIGHTS_METADATA_CHANGED"), eq("DIGITAL_TITLE"), eq(22L),
                contains("title=Old title"), contains("title=Updated title"));
    }

    @Test
    void archivesTitleAndWritesAuditEvent() {
        DigitalTitle existing = new DigitalTitle();
        existing.setId(33L);
        existing.setActive(true);
        when(digitalTitles.findByIdForUpdate(33L)).thenReturn(java.util.Optional.of(existing));
        when(digitalTitles.save(existing)).thenReturn(existing);

        service.archive(33L);

        assertFalse(existing.isActive());
        verify(audit).record("DIGITAL_TITLE_ARCHIVED", "DIGITAL_TITLE", 33L, "active=true", "active=false");
    }

    @Test
    void requiresExplicitLoanPolicyForLicensedTitles() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void storesConfiguredLoanPeriodAndConcurrentReaderLimit() {
        DigitalTitleRequest request = request(DigitalTitle.Format.EPUB, DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        request.setLoanPeriodDays(14);
        request.setMaxConcurrentReaders(3);
        when(digitalTitles.save(any(DigitalTitle.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DigitalTitle created = service.create(request);

        assertEquals(14, created.getLoanPeriodDays());
        assertEquals(3, created.getMaxConcurrentReaders());
        assertEquals(DigitalTitle.RightsReviewStatus.PENDING, created.getRightsReviewStatus());
    }

    @Test
    void rejectsLoanPolicyForPublicDomainTitles() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setLoanPeriodDays(14);
        request.setMaxConcurrentReaders(2);
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void requiresExternalUrlForExternalLinkFormat() {
        DigitalTitleRequest request = request(DigitalTitle.Format.EXTERNAL_LINK, DigitalTitle.RightsStatus.LINK_ONLY);
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void rejectsExternalUrlForUploadedFileFormats() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setExternalUrl("https://example.org/book.pdf");
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void rejectsNonHttpsRightsEvidenceUrl() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setRightsEvidenceUrl("http://example.org/licence");
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void externalLinkMustUseLinkOnlyRights() {
        DigitalTitleRequest request = request(DigitalTitle.Format.EXTERNAL_LINK, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setExternalUrl("https://rights-holder.example/book");
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }


    @Test
    void rejectsRightsEvidenceUrlContainingEmbeddedCredentials() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setRightsEvidenceUrl("https://user:secret@example.org/rights");
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void rejectsHttpsUrlWithoutHost() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setRightsEvidenceUrl("https:////");
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void linkOnlyRightsCannotBeUsedForPdf() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.LINK_ONLY);
        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void externalLinkRequiresLinkOnlyRightsAndValidHttpsTarget() {
        DigitalTitleRequest request = request(DigitalTitle.Format.EXTERNAL_LINK, DigitalTitle.RightsStatus.LINK_ONLY);
        request.setExternalUrl("https://reader.example.org/title/123");
        when(digitalTitles.save(any(DigitalTitle.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DigitalTitle created = service.create(request);

        assertEquals(DigitalTitle.Format.EXTERNAL_LINK, created.getFormat());
        assertEquals(DigitalTitle.RightsStatus.LINK_ONLY, created.getRightsStatus());
        assertEquals("https://reader.example.org/title/123", created.getExternalUrl());
        verify(digitalTitles).save(any(DigitalTitle.class));
    }

    private DigitalTitleRequest request(DigitalTitle.Format format, DigitalTitle.RightsStatus rights) {
        DigitalTitleRequest request = new DigitalTitleRequest();
        request.setTitle(" Open Library Example ");
        request.setAuthor("Author");
        request.setDescription("Bibliographic metadata only.");
        request.setLanguage("en");
        request.setRightsEvidenceUrl("https://rights.example.org/record/123");
        request.setFormat(format);
        request.setRightsStatus(rights);
        return request;
    }
}