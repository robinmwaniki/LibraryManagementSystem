package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalBookmark;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.DigitalBookmarkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class DigitalBookmarkService {
    private static final int MAX_PAGE_NUMBER = 100000;
    private final LibraryUserService users;
    private final DigitalTitleService titles;
    private final DigitalBookmarkRepository bookmarks;
    private final DigitalLoanService loans;

    @Transactional(readOnly = true)
    public List<DigitalBookmark> list(String username, Long titleId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        requireEligibleTitle(username, titleId, DigitalTitle.Format.PDF);
        return bookmarks.findAllByLibraryUserIdAndDigitalTitleIdAndLocationCfiIsNullOrderByPageNumberAsc(
                account.getId(), titleId);
    }

    public DigitalBookmark create(String username, Long titleId, int page, String label) {
        if (page < 1 || page > MAX_PAGE_NUMBER) {
            throw new IllegalArgumentException("Page number must be between 1 and 100000.");
        }
        if (label != null && label.trim().length() > 120) {
            throw new IllegalArgumentException("Bookmark label cannot exceed 120 characters.");
        }
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        DigitalTitle title = requireEligibleTitle(username, titleId, DigitalTitle.Format.PDF);
        DigitalBookmark bookmark = new DigitalBookmark();
        bookmark.setLibraryUser(account);
        bookmark.setMember(account.getMember());
        bookmark.setDigitalTitle(title);
        bookmark.setPageNumber(page);
        bookmark.setLabel(label == null || label.isBlank() ? null : label.trim());
        return bookmarks.save(bookmark);
    }

    @Transactional(readOnly = true)
    public List<DigitalBookmark> listEpub(String username, Long titleId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        requireEligibleTitle(username, titleId, DigitalTitle.Format.EPUB);
        return bookmarks.findAllByLibraryUserIdAndDigitalTitleIdAndLocationCfiIsNotNullOrderByCreatedAtAsc(
                account.getId(), titleId);
    }

    public DigitalBookmark createEpub(String username, Long titleId, String cfi, String label) {
        validateEpubCfi(cfi);
        if (label != null && label.trim().length() > 120) {
            throw new IllegalArgumentException("Bookmark label cannot exceed 120 characters.");
        }
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        DigitalTitle title = requireEligibleTitle(username, titleId, DigitalTitle.Format.EPUB);
        DigitalBookmark bookmark = new DigitalBookmark();
        bookmark.setLibraryUser(account);
        bookmark.setMember(account.getMember());
        bookmark.setDigitalTitle(title);
        bookmark.setPageNumber(1);
        bookmark.setLocationCfi(cfi);
        bookmark.setLabel(label == null || label.isBlank() ? null : label.trim());
        return bookmarks.save(bookmark);
    }

    public void deleteEpub(String username, Long titleId, Long bookmarkId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        requireEligibleTitle(username, titleId, DigitalTitle.Format.EPUB);
        DigitalBookmark bookmark = bookmarks.findByIdAndLibraryUserIdAndDigitalTitleId(
                        bookmarkId, account.getId(), titleId)
                .filter(item -> item.getLocationCfi() != null)
                .orElseThrow(() -> new IllegalArgumentException("Bookmark was not found."));
        bookmarks.delete(bookmark);
    }

    public void delete(String username, Long titleId, Long bookmarkId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        requireEligibleTitle(username, titleId, DigitalTitle.Format.PDF);
        DigitalBookmark bookmark = bookmarks.findByIdAndLibraryUserIdAndDigitalTitleId(
                        bookmarkId, account.getId(), titleId)
                .filter(item -> item.getLocationCfi() == null)
                .orElseThrow(() -> new IllegalArgumentException("Bookmark was not found."));
        bookmarks.delete(bookmark);
    }

    private DigitalTitle requireEligibleTitle(String username, Long titleId, DigitalTitle.Format expectedFormat) {
        DigitalTitle title = titles.getActive(titleId);
        if (title.getRightsReviewStatus() != DigitalTitle.RightsReviewStatus.APPROVED
                || title.getFormat() != expectedFormat
                || title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()
                || title.getStorageKey() == null || title.getStorageKey().isBlank()
                || title.getStoredContentLength() == null || title.getStoredContentLength() <= 0) {
            throw new IllegalStateException("Bookmarks are unavailable until an authorized digital file is stored.");
        }

        String expectedContentType = expectedFormat == DigitalTitle.Format.PDF
                ? "application/pdf" : "application/epub+zip";
        if (!expectedContentType.equals(title.getStoredContentType())) {
            throw new IllegalStateException("Stored digital content format does not match the catalogue title.");
        }

        if (title.getRightsStatus() == DigitalTitle.RightsStatus.PUBLIC_DOMAIN
                || title.getRightsStatus() == DigitalTitle.RightsStatus.OPEN_ACCESS) {
            return title;
        }
        if (title.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_LICENSED
                || title.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_OWNED) {
            loans.requireActiveLoan(username, titleId);
            return title;
        }
        throw new IllegalStateException("Bookmarks are unavailable for this title's access policy.");
    }

    private void validateEpubCfi(String cfi) {
        if (cfi == null || cfi.length() > 1000 || !cfi.matches("^epubcfi\\(.+\\)$")
                || cfi.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("A valid EPUB CFI location is required.");
        }
    }
}
