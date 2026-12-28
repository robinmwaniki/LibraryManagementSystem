package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DigitalRightsReviewServiceTest {
    @Mock private DigitalTitleRepository titles;
    @Mock private AuditService audit;
    @InjectMocks private DigitalRightsReviewService service;

    @Test
    void approvalRecordsReviewerAndAuditEvent() {
        DigitalTitle title = title();
        when(titles.findByIdForUpdate(9L)).thenReturn(Optional.of(title));
        when(titles.save(title)).thenReturn(title);

        DigitalTitle reviewed = service.review(9L, DigitalTitle.RightsReviewStatus.APPROVED,
                "Evidence verified", "admin");

        assertEquals(DigitalTitle.RightsReviewStatus.APPROVED, reviewed.getRightsReviewStatus());
        assertEquals("admin", reviewed.getRightsReviewedBy());
        assertNotNull(reviewed.getRightsReviewedAt());
        assertEquals("Evidence verified", reviewed.getRightsReviewNotes());
        verify(audit).record(eq("DIGITAL_RIGHTS_APPROVED"), eq("DIGITAL_TITLE"), eq(9L),
                eq("reviewStatus=PENDING"), contains("reviewStatus=APPROVED"));
        verify(titles).findByIdForUpdate(9L);
        verify(titles, never()).findById(9L);
    }

    @Test
    void rejectionRequiresReasonAndRecordsDecision() {
        DigitalTitle title = title();
        when(titles.findByIdForUpdate(9L)).thenReturn(Optional.of(title));
        when(titles.save(title)).thenReturn(title);

        assertThrows(IllegalArgumentException.class,
                () -> service.review(9L, DigitalTitle.RightsReviewStatus.REJECTED, " ", "admin"));
        DigitalTitle rejected = service.review(9L, DigitalTitle.RightsReviewStatus.REJECTED,
                "Evidence does not establish distribution rights", "admin");

        assertEquals(DigitalTitle.RightsReviewStatus.REJECTED, rejected.getRightsReviewStatus());
        assertEquals("Evidence does not establish distribution rights", rejected.getRightsReviewNotes());
        verify(audit).record(eq("DIGITAL_RIGHTS_REJECTED"), eq("DIGITAL_TITLE"), eq(9L),
                anyString(), contains("reviewStatus=REJECTED"));
    }

    @Test
    void cannotApproveMissingEvidenceOrSetPendingAsDecision() {
        DigitalTitle title = title();
        title.setRightsEvidenceUrl(" ");
        when(titles.findByIdForUpdate(9L)).thenReturn(Optional.of(title));

        assertThrows(IllegalStateException.class,
                () -> service.review(9L, DigitalTitle.RightsReviewStatus.APPROVED, null, "admin"));
        assertThrows(IllegalArgumentException.class,
                () -> service.review(9L, DigitalTitle.RightsReviewStatus.PENDING, null, "admin"));
        verify(titles, never()).save(any());
        verifyNoInteractions(audit);
    }

    @Test
    void inactiveOrMissingTitlesCannotBeReviewed() {
        when(titles.findByIdForUpdate(9L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class,
                () -> service.review(9L, DigitalTitle.RightsReviewStatus.APPROVED, null, "admin"));
        verifyNoInteractions(audit);
    }

    private DigitalTitle title() {
        DigitalTitle title = new DigitalTitle();
        title.setId(9L);
        title.setActive(true);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsEvidenceUrl("https://rights.example.org/record/9");
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
        return title;
    }
}
