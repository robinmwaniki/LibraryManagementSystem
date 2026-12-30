package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.DigitalBookmarkRepository;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DigitalBookmarkServiceTest {
    private final LibraryUserService users = mock(LibraryUserService.class);
    private final DigitalTitleService titles = mock(DigitalTitleService.class);
    private final DigitalBookmarkRepository bookmarks = mock(DigitalBookmarkRepository.class);
    private final DigitalLoanService loans = mock(DigitalLoanService.class);
    private final DigitalBookmarkService service = new DigitalBookmarkService(users, titles, bookmarks, loans);

    @Test
    void createsBookmarkForAuthenticatedMemberOnly() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligiblePdf();
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);
        when(bookmarks.save(any())).thenAnswer(call -> call.getArgument(0));
        DigitalBookmark saved = service.create("reader", 4L, 6, "Chapter 2");
        assertSame(member, saved.getMember());
        assertSame(title, saved.getDigitalTitle());
        assertEquals(6, saved.getPageNumber());
        assertEquals("Chapter 2", saved.getLabel());
        verifyNoInteractions(loans);
    }

    @Test
    void rejectedRightsBlockExistingLoanBookmarksAndDoNotReadOrWriteThem() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligiblePdf();
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.REJECTED);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);

        assertThrows(IllegalStateException.class, () -> service.list("reader", 4L));
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, "Page 2"));

        verifyNoInteractions(bookmarks, loans);
    }

    @Test
    void refusesBookmarksUntilRightsEvidenceHasBeenApproved() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligiblePdf();
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);
        assertThrows(IllegalStateException.class, () -> service.list("reader", 4L));
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, null));
        verifyNoInteractions(bookmarks, loans);
    }

    @Test
    void rejectsEpubFromPdfPageBookmarkEndpoints() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligibleEpub();
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);

        assertThrows(IllegalStateException.class, () -> service.list("reader", 4L));
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, null));
        verifyNoInteractions(bookmarks, loans);
    }

    @Test
    void refusesDeletingAnotherMembersBookmark() {
        Member member = new Member(); member.setId(8L);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(eligiblePdf());
        when(bookmarks.findByIdAndLibraryUserIdAndDigitalTitleId(44L, 71L, 4L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.delete("reader", 4L, 44L));
        verify(bookmarks, never()).delete(any(DigitalBookmark.class));
        verifyNoInteractions(loans);
    }

    @Test
    void refusesDeletingOwnBookmarkThroughAnotherTitlesNestedUrl() {
        Member member = new Member(); member.setId(8L);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(5L)).thenReturn(eligiblePdf());
        when(bookmarks.findByIdAndLibraryUserIdAndDigitalTitleId(44L, 71L, 5L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> service.delete("reader", 5L, 44L));

        verify(bookmarks).findByIdAndLibraryUserIdAndDigitalTitleId(44L, 71L, 5L);
        verify(bookmarks, never()).delete(any(DigitalBookmark.class));
        verifyNoInteractions(loans);
    }

    @Test
    void rejectsInvalidPagesAndRestrictedTitlesWithoutAnActiveLoan() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = new DigitalTitle();
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/licence");
        title.setStorageKey("digital-titles/4/licensed.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(2048L);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);
        doThrow(new IllegalStateException("No active loan"))
                .when(loans).requireActiveLoan("reader", 4L);
        assertThrows(IllegalArgumentException.class, () -> service.create("reader", 4L, 0, null));
        assertThrows(IllegalArgumentException.class, () -> service.create("reader", 4L, 100001, null));
        assertThrows(IllegalStateException.class, () -> service.list("reader", 4L));
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, null));
        verifyNoInteractions(bookmarks);
    }

    @Test
    void refusesBookmarksUntilRightsEvidenceAndStoredPdfExist() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = new DigitalTitle();
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsEvidenceUrl("https://example.org/rights");
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, null));
        verifyNoInteractions(bookmarks, loans);
    }

    @Test
    void createsEpubBookmarksUsingValidatedCfiLocations() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligibleEpub();
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);
        when(bookmarks.save(any())).thenAnswer(call -> call.getArgument(0));
        String cfi = "epubcfi(/6/4[chapter01]!/4/2/14)";

        DigitalBookmark saved = service.createEpub("reader", 4L, cfi, "Chapter 1");

        assertSame(member, saved.getMember());
        assertSame(title, saved.getDigitalTitle());
        assertEquals(cfi, saved.getLocationCfi());
        assertEquals("Chapter 1", saved.getLabel());
        assertThrows(IllegalArgumentException.class, () -> service.createEpub("reader", 4L, "not-a-cfi", null));
        verifyNoInteractions(loans);
    }

    @Test
    void allowsPdfAndEpubBookmarksForRestrictedTitlesOnlyWithActiveLoans() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligiblePdf();
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(title);
        when(bookmarks.save(any())).thenAnswer(call -> call.getArgument(0));
        when(bookmarks.findAllByLibraryUserIdAndDigitalTitleIdAndLocationCfiIsNullOrderByPageNumberAsc(71L, 4L))
                .thenReturn(List.of());

        assertTrue(service.list("reader", 4L).isEmpty());
        assertEquals(6, service.create("reader", 4L, 6, "Page 6").getPageNumber());

        title.setFormat(DigitalTitle.Format.EPUB);
        title.setStorageKey("digital-titles/4/licensed.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(4096L);
        when(bookmarks.findAllByLibraryUserIdAndDigitalTitleIdAndLocationCfiIsNotNullOrderByCreatedAtAsc(71L, 4L))
                .thenReturn(List.of());

        assertTrue(service.listEpub("reader", 4L).isEmpty());
        String cfi = "epubcfi(/6/4[chapter01]!/4/2/14)";
        assertEquals(cfi, service.createEpub("reader", 4L, cfi, "Chapter 1").getLocationCfi());
        verify(loans, times(4)).requireActiveLoan("reader", 4L);
    }

    @Test
    void refusesDeletingAnotherMembersEpubBookmark() {
        Member member = new Member(); member.setId(8L);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(eligibleEpub());
        when(bookmarks.findByIdAndLibraryUserIdAndDigitalTitleId(44L, 71L, 4L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> service.deleteEpub("reader", 4L, 44L));

        verify(bookmarks).findByIdAndLibraryUserIdAndDigitalTitleId(44L, 71L, 4L);
        verify(bookmarks, never()).delete(any(DigitalBookmark.class));
        verifyNoInteractions(loans);
    }

    @Test
    void refusesDeletingPdfBookmarkThroughEpubEndpoint() {
        Member member = new Member(); member.setId(8L);
        DigitalBookmark pdfBookmark = new DigitalBookmark();
        pdfBookmark.setPageNumber(12);
        when(users.requireDigitalReaderAccountForUsername("reader")).thenReturn(accountFor(member));
        when(titles.getActive(4L)).thenReturn(eligibleEpub());
        when(bookmarks.findByIdAndLibraryUserIdAndDigitalTitleId(44L, 71L, 4L))
                .thenReturn(Optional.of(pdfBookmark));

        assertThrows(IllegalArgumentException.class, () -> service.deleteEpub("reader", 4L, 44L));

        verify(bookmarks, never()).delete(any(DigitalBookmark.class));
        verifyNoInteractions(loans);
    }

    @Test
    void rejectsMalformedAndOversizedEpubCfisBeforeDatabaseAccess() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createEpub("reader", 4L, "epubcfi()", null));
        assertThrows(IllegalArgumentException.class,
                () -> service.createEpub("reader", 4L, "epubcfi(" + "x".repeat(1000) + ")", null));
        assertThrows(IllegalArgumentException.class,
                () -> service.createEpub("reader", 4L, "epubcfi(/6/" + Character.toString((char) 1) + ")", null));

        verifyNoInteractions(users, titles, bookmarks, loans);
    }

    @Test
    void rejectsOversizedBookmarkLabelsBeforeDatabaseAccess() {
        assertThrows(IllegalArgumentException.class,
                () -> service.createEpub("reader", 4L, "epubcfi(/6/4)", "x".repeat(121)));
        verifyNoInteractions(users, titles, bookmarks, loans);
    }

    private LibraryUser accountFor(Member member) {
        LibraryUser account = new LibraryUser();
        account.setId(71L);
        account.setRole(LibraryUser.Role.MEMBER);
        account.setEnabled(true);
        account.setMember(member);
        return account;
    }

    @Test
    void digitalOnlyReaderCanCreateAndListOwnPdfBookmarkWithoutMember() {
        LibraryUser digitalOnly = new LibraryUser();
        digitalOnly.setId(92L);
        digitalOnly.setRole(LibraryUser.Role.MEMBER);
        digitalOnly.setEnabled(true);
        digitalOnly.setEmail("digital-reader@example.test");
        digitalOnly.setEmailVerified(true);
        when(users.requireDigitalReaderAccountForUsername("digital-reader")).thenReturn(digitalOnly);
        when(titles.getActive(4L)).thenReturn(eligiblePdf());
        when(bookmarks.save(any())).thenAnswer(call -> call.getArgument(0));

        DigitalBookmark saved = service.create("digital-reader", 4L, 11, "Saved page");

        assertNull(saved.getMember());
        assertSame(digitalOnly, saved.getLibraryUser());
        assertEquals(11, saved.getPageNumber());
        when(bookmarks.findAllByLibraryUserIdAndDigitalTitleIdAndLocationCfiIsNullOrderByPageNumberAsc(92L, 4L))
                .thenReturn(List.of(saved));
        assertEquals(1, service.list("digital-reader", 4L).size());
        verify(bookmarks).save(any(DigitalBookmark.class));
    }

    private DigitalTitle eligiblePdf() {
        DigitalTitle title = new DigitalTitle();
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.PUBLIC_DOMAIN);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/rights");
        title.setStorageKey("digital-titles/4/test.pdf");
        title.setStoredContentType("application/pdf");
        title.setStoredContentLength(2048L);
        return title;
    }

    private DigitalTitle eligibleEpub() {
        DigitalTitle title = new DigitalTitle();
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/epub-rights");
        title.setStorageKey("digital-titles/4/test.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(4096L);
        return title;
    }
}
