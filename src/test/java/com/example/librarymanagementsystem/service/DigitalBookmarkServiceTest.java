package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.*;
import com.example.librarymanagementsystem.repository.DigitalBookmarkRepository;
import org.junit.jupiter.api.Test;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DigitalBookmarkServiceTest {
    private final LibraryUserService users = mock(LibraryUserService.class);
    private final DigitalTitleService titles = mock(DigitalTitleService.class);
    private final DigitalBookmarkRepository bookmarks = mock(DigitalBookmarkRepository.class);
    private final DigitalBookmarkService service = new DigitalBookmarkService(users, titles, bookmarks);

    @Test
    void createsBookmarkForAuthenticatedMemberOnly() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligiblePdf();
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(4L)).thenReturn(title);
        when(bookmarks.save(any())).thenAnswer(call -> call.getArgument(0));
        DigitalBookmark saved = service.create("reader", 4L, 6, "Chapter 2");
        assertSame(member, saved.getMember());
        assertSame(title, saved.getDigitalTitle());
        assertEquals(6, saved.getPageNumber());
        assertEquals("Chapter 2", saved.getLabel());
    }

    @Test
    void refusesBookmarksUntilRightsEvidenceHasBeenApproved() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = eligiblePdf();
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(4L)).thenReturn(title);
        assertThrows(IllegalStateException.class, () -> service.list("reader", 4L));
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, null));
        verifyNoInteractions(bookmarks);
    }

    @Test
    void rejectsEpubFromPdfPageBookmarkEndpointsUntilEpubLocationsAreSupported() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = new DigitalTitle();
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/epub-rights");
        title.setStorageKey("digital-titles/4/test.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(4096L);
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(4L)).thenReturn(title);

        assertThrows(IllegalStateException.class, () -> service.list("reader", 4L));
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, null));
        verifyNoInteractions(bookmarks);
    }

    @Test
    void refusesDeletingAnotherMembersBookmark() {
        Member member = new Member(); member.setId(8L);
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(4L)).thenReturn(eligiblePdf());
        when(bookmarks.findByIdAndMemberIdAndDigitalTitleId(44L, 8L, 4L)).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.delete("reader", 4L, 44L));
        verify(bookmarks, never()).delete(any(DigitalBookmark.class));
    }

    @Test
    void refusesDeletingOwnBookmarkThroughAnotherTitlesNestedUrl() {
        Member member = new Member(); member.setId(8L);
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(5L)).thenReturn(eligiblePdf());
        when(bookmarks.findByIdAndMemberIdAndDigitalTitleId(44L, 8L, 5L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> service.delete("reader", 5L, 44L));

        verify(bookmarks).findByIdAndMemberIdAndDigitalTitleId(44L, 8L, 5L);
        verify(bookmarks, never()).delete(any(DigitalBookmark.class));
    }

    @Test
    void rejectsInvalidPagesAndRestrictedTitles() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = new DigitalTitle();
        title.setFormat(DigitalTitle.Format.PDF);
        title.setRightsStatus(DigitalTitle.RightsStatus.LIBRARY_LICENSED);
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(4L)).thenReturn(title);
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
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(4L)).thenReturn(title);
        assertThrows(IllegalStateException.class, () -> service.create("reader", 4L, 2, null));
        verifyNoInteractions(bookmarks);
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

    @Test
    void createsEpubBookmarksUsingValidatedCfiLocations() {
        Member member = new Member(); member.setId(8L);
        DigitalTitle title = new DigitalTitle();
        title.setFormat(DigitalTitle.Format.EPUB);
        title.setRightsStatus(DigitalTitle.RightsStatus.OPEN_ACCESS);
        title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.APPROVED);
        title.setRightsEvidenceUrl("https://example.org/epub-rights");
        title.setStorageKey("digital-titles/4/test.epub");
        title.setStoredContentType("application/epub+zip");
        title.setStoredContentLength(4096L);
        when(users.requireActiveMemberForUsername("reader")).thenReturn(member);
        when(titles.getActive(4L)).thenReturn(title);
        when(bookmarks.save(any())).thenAnswer(call -> call.getArgument(0));
        String cfi = "epubcfi(/6/4[chapter01]!/4/2/14)";

        DigitalBookmark saved = service.createEpub("reader", 4L, cfi, "Chapter 1");

        assertSame(member, saved.getMember());
        assertSame(title, saved.getDigitalTitle());
        assertEquals(cfi, saved.getLocationCfi());
        assertEquals("Chapter 1", saved.getLabel());
        assertThrows(IllegalArgumentException.class, () -> service.createEpub("reader", 4L, "not-a-cfi", null));
    }
}
