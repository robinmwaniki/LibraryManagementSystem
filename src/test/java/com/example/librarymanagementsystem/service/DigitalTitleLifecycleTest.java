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

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DigitalTitleLifecycleTest {
    @Mock private DigitalTitleRepository digitalTitles;
    @Mock private BookRepository books;
    @Mock private AuditService audit;
    @InjectMocks private DigitalTitleService service;

    @Test
    void archivedTitleCannotBeRetrievedFromMemberCatalogue() {
        DigitalTitle archived = title();
        archived.setActive(false);
        when(digitalTitles.findById(42L)).thenReturn(Optional.of(archived));

        assertThrows(IllegalArgumentException.class, () -> service.getActive(42L));
    }

    @Test
    void archiveIsSoftAndPersistsInactiveState() {
        DigitalTitle active = title();
        when(digitalTitles.findByIdForUpdate(42L)).thenReturn(Optional.of(active));
        when(digitalTitles.save(active)).thenReturn(active);

        service.archive(42L);

        assertFalse(active.isActive());
        verify(digitalTitles).save(active);
        verify(digitalTitles, never()).delete(any());
    }

    @Test
    void cannotArchiveAnAlreadyArchivedTitle() {
        DigitalTitle archived = title();
        archived.setActive(false);
        when(digitalTitles.findByIdForUpdate(42L)).thenReturn(Optional.of(archived));

        assertThrows(IllegalArgumentException.class, () -> service.archive(42L));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void rejectsRightsEvidenceUrlContainingEmbeddedCredentials() {
        DigitalTitleRequest request = request();
        request.setRightsEvidenceUrl("https://user:password@rights.example.org/record/123");

        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void requiresRightsEvidenceBeforeCreatingDigitalTitle() {
        DigitalTitleRequest request = request();
        request.setRightsEvidenceUrl("  ");

        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void linkOnlyRightsCannotBeAssignedToAnUploadedFileFormat() {
        DigitalTitleRequest request = request();
        request.setRightsStatus(DigitalTitle.RightsStatus.LINK_ONLY);
        request.setFormat(DigitalTitle.Format.PDF);

        assertThrows(IllegalArgumentException.class, () -> service.create(request));
        verify(digitalTitles, never()).save(any());
    }

    @Test
    void cannotChangeFormatWhileStoredDigitalContentExists() {
        DigitalTitle existing = title();
        existing.setId(42L);
        existing.setStorageKey("digital-titles/42/content.pdf");
        existing.setStoredContentType("application/pdf");
        existing.setStoredContentLength(1024L);
        DigitalTitleRequest update = request();
        update.setFormat(DigitalTitle.Format.EPUB);
        when(digitalTitles.findByIdForUpdate(42L)).thenReturn(Optional.of(existing));

        assertThrows(IllegalArgumentException.class, () -> service.update(42L, update));

        verify(digitalTitles, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test
    void validExternalLinkRequiresHttpsAndLinkOnlyRights() {
        DigitalTitleRequest request = request();
        request.setFormat(DigitalTitle.Format.EXTERNAL_LINK);
        request.setRightsStatus(DigitalTitle.RightsStatus.LINK_ONLY);
        request.setExternalUrl("https://publisher.example.org/preview/123");
        when(digitalTitles.save(any(DigitalTitle.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DigitalTitle saved = service.create(request);

        assertEquals(DigitalTitle.Format.EXTERNAL_LINK, saved.getFormat());
        assertEquals(DigitalTitle.RightsStatus.LINK_ONLY, saved.getRightsStatus());
        assertEquals("https://publisher.example.org/preview/123", saved.getExternalUrl());
    }

    private DigitalTitle title() {
        DigitalTitle title = new DigitalTitle();
        title.setTitle("Rights-cleared test title");
        title.setAuthor("Test Author");
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsEvidenceUrl("https://rights.example.org/record/123");
        return title;
    }

    private DigitalTitleRequest request() {
        DigitalTitleRequest request = new DigitalTitleRequest();
        request.setTitle("Rights-cleared test title");
        request.setAuthor("Test Author");
        request.setFormat(DigitalTitle.Format.PDF);
        request.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        request.setRightsEvidenceUrl("https://rights.example.org/record/123");
        return request;
    }
}
