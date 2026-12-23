package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.dto.DigitalTitleRequest;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import org.junit.jupiter.api.Test;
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
    @InjectMocks private DigitalTitleService service;

    @Test
    void createsMetadataOnlyPublicDomainPdfTitle() {
        DigitalTitleRequest request = request(DigitalTitle.Format.PDF, DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        when(digitalTitles.save(any(DigitalTitle.class))).thenAnswer(invocation -> invocation.getArgument(0));
        DigitalTitle created = service.create(request);
        assertEquals("Open Library Example", created.getTitle());
        assertEquals(DigitalTitle.Format.PDF, created.getFormat());
        assertEquals(DigitalTitle.RightsStatus.PUBLIC_DOMAIN, created.getRightsStatus());
        assertTrue(created.isActive());
        verify(digitalTitles).save(any(DigitalTitle.class));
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