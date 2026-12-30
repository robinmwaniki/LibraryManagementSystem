package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalReadingProgress;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.DigitalReadingProgressRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class DigitalReadingProgressServiceTest {
    private final LibraryUserService users = mock(LibraryUserService.class);
    private final DigitalTitleService titles = mock(DigitalTitleService.class);
    private final DigitalReadingProgressRepository progress = mock(DigitalReadingProgressRepository.class);
    private final DigitalLoanService loans = mock(DigitalLoanService.class);
    private final DigitalReadingProgressService service = new DigitalReadingProgressService(users, titles, progress, loans);
    private final Member member = new Member();
    private final DigitalTitle title = new DigitalTitle();

    @BeforeEach
    void setup() {
        member.setId(7L);
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/rights");
        title.setStorageKey("digital-titles/12/test.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(1024L);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(12L)).thenReturn(title);
    }

    @Test
    void defaultsToFirstPageAndSavesForAuthenticatedMember() {
        assertEquals(1, service.getPage("reader", 12L));
        when(progress.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertEquals(4, service.savePage("reader", 12L, 4));
        var captor = org.mockito.ArgumentCaptor.forClass(DigitalReadingProgress.class);
        verify(progress).save(captor.capture());
        assertSame(member, captor.getValue().getMember());
        assertEquals(71L, captor.getValue().getLibraryUser().getId());
        assertSame(title, captor.getValue().getDigitalTitle());
        verify(progress, times(2)).findByLibraryUserIdAndDigitalTitleId(71L, 12L);
        verifyNoInteractions(loans);
    }

    @Test
    void updatesExistingProgress() {
        var existing = new DigitalReadingProgress();
        existing.setPageNumber(3);
        when(progress.findByLibraryUserIdAndDigitalTitleId(71L, 12L)).thenReturn(Optional.of(existing));
        when(progress.save(existing)).thenReturn(existing);
        assertEquals(3, service.getPage("reader", 12L));
        assertEquals(9, service.savePage("reader", 12L, 9));
        assertEquals(9, existing.getPageNumber());
    }

    @Test
    void rejectsInvalidPagesAndRestrictedTitlesWithoutAnActiveLoan() {
        assertThrows(IllegalArgumentException.class, () -> service.savePage("reader", 12L, 0));
        assertThrows(IllegalArgumentException.class, () -> service.savePage("reader", 12L, 100001));
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        doThrow(new IllegalStateException("No active loan"))
                .when(loans).requireActiveLoan("reader", 12L);
        assertThrows(IllegalStateException.class, () -> service.getPage("reader", 12L));
        assertThrows(IllegalStateException.class, () -> service.savePage("reader", 12L, 2));
        verifyNoInteractions(progress);
    }

    @Test
    void rejectedRightsBlockExistingLoanReadingProgress() {
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.REJECTED);

        assertThrows(IllegalStateException.class, () -> service.getPage("reader", 12L));
        assertThrows(IllegalStateException.class, () -> service.savePage("reader", 12L, 3));

        verifyNoInteractions(progress, loans);
    }

    @Test
    void refusesProgressUntilRightsEvidenceHasBeenApproved() {
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
        assertThrows(IllegalStateException.class, () -> service.getPage("reader", 12L));
        assertThrows(IllegalStateException.class, () -> service.savePage("reader", 12L, 3));
        verifyNoInteractions(progress, loans);
    }

    @Test
    void rejectsEpubFromPdfPageProgressEndpoints() {
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/epub-rights");
        title.setStorageKey("digital-titles/12/test.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(4096L);

        assertThrows(IllegalStateException.class, () -> service.getPage("reader", 12L));
        assertThrows(IllegalStateException.class, () -> service.savePage("reader", 12L, 2));
        verifyNoInteractions(progress, loans);
    }

    @Test
    void rejectsUnavailableMember() {
        when(users.requireDigitalReaderAccountForUsername("reader")).thenThrow(new IllegalStateException());
        assertThrows(IllegalStateException.class, () -> service.getPage("reader", 12L));
        verifyNoInteractions(titles, progress, loans);
    }

    @Test
    void refusesProgressUntilRightsEvidenceAndStoredPdfExist() {
        title.setStorageKey(null);
        assertThrows(IllegalStateException.class, () -> service.getPage("reader", 12L));
        title.setStorageKey("digital-titles/12/test.pdf");
        title.setRightsEvidenceUrl(null);
        assertThrows(IllegalStateException.class, () -> service.savePage("reader", 12L, 2));
        verifyNoInteractions(progress, loans);
    }

    @Test
    void persistsAndValidatesEpubCfiLocationsForTheAuthenticatedMember() {
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setStorageKey("digital-titles/12/test.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(4096L);
        when(progress.save(any())).thenAnswer(call -> call.getArgument(0));
        String cfi = "epubcfi(/6/4[chapter01]!/4/2/14)";

        assertNull(service.getEpubLocation("reader", 12L));
        assertEquals(cfi, service.saveEpubLocation("reader", 12L, cfi));
        var captor = org.mockito.ArgumentCaptor.forClass(DigitalReadingProgress.class);
        verify(progress).save(captor.capture());
        assertEquals(cfi, captor.getValue().getLocationCfi());
        assertSame(member, captor.getValue().getMember());
        assertSame(title, captor.getValue().getDigitalTitle());
        assertThrows(IllegalArgumentException.class, () -> service.saveEpubLocation("reader", 12L, "javascript:alert(1)"));
        verifyNoInteractions(loans);
    }

    @Test
    void digitalOnlyReaderCanSaveAndRetrievePdfProgressWithoutMember() {
        var digitalOnly = new com.example.librarymanagementsystem.model.LibraryUser();
        digitalOnly.setId(92L);
        digitalOnly.setRole(com.example.librarymanagementsystem.model.LibraryUser.Role.MEMBER);
        digitalOnly.setEnabled(true);
        digitalOnly.setEmail("digital-reader@example.test");
        digitalOnly.setEmailVerified(true);
        when(users.requireDigitalReaderAccountForUsername("digital-reader")).thenReturn(digitalOnly);
        when(titles.getActive(12L)).thenReturn(title);
        when(progress.save(any())).thenAnswer(call -> call.getArgument(0));

        assertEquals(5, service.savePage("digital-reader", 12L, 5));
        var captor = org.mockito.ArgumentCaptor.forClass(DigitalReadingProgress.class);
        verify(progress).save(captor.capture());
        assertNull(captor.getValue().getMember());
        assertSame(digitalOnly, captor.getValue().getLibraryUser());
        when(progress.findByLibraryUserIdAndDigitalTitleId(92L, 12L))
                .thenReturn(Optional.of(captor.getValue()));
        assertEquals(5, service.getPage("digital-reader", 12L));
    }

    private com.example.librarymanagementsystem.model.LibraryUser accountFor(Member member) {
        var account = new com.example.librarymanagementsystem.model.LibraryUser();
        account.setId(71L);
        account.setRole(com.example.librarymanagementsystem.model.LibraryUser.Role.MEMBER);
        account.setEnabled(true);
        account.setMember(member);
        return account;
    }

    @Test
    void allowsPdfAndEpubProgressForRestrictedTitlesOnlyWithActiveLoans() {
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setFormat(DigitalTitle.Format.PDF);
        when(progress.save(any())).thenAnswer(call -> call.getArgument(0));
        assertEquals(1, service.getPage("reader", 12L));
        assertEquals(6, service.savePage("reader", 12L, 6));
        verify(loans, times(2)).requireActiveLoan("reader", 12L);

        title.setFormat(DigitalTitle.Format.EPUB);
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(4096L);
        String cfi = "epubcfi(/6/4[chapter01]!/4/2/14)";
        assertNull(service.getEpubLocation("reader", 12L));
        assertEquals(cfi, service.saveEpubLocation("reader", 12L, cfi));
        verify(loans, times(4)).requireActiveLoan("reader", 12L);
    }
}
