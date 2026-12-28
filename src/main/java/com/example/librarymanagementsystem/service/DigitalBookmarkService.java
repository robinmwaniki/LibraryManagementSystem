package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalBookmark;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.DigitalBookmarkRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service @RequiredArgsConstructor @Transactional
public class DigitalBookmarkService {
    private static final int MAX_PAGE_NUMBER = 100000;
    private final LibraryUserService users;
    private final DigitalTitleService titles;
    private final DigitalBookmarkRepository bookmarks;

    @Transactional(readOnly = true)
    public List<DigitalBookmark> list(String username, Long titleId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleTitle(titleId);
        return bookmarks.findAllByMemberIdAndDigitalTitleIdAndLocationCfiIsNullOrderByPageNumberAsc(member.getId(), titleId);
    }

    public DigitalBookmark create(String username, Long titleId, int page, String label) {
        if (page < 1 || page > MAX_PAGE_NUMBER) throw new IllegalArgumentException("Page number must be between 1 and 100000.");
        if (label != null && label.trim().length() > 120) throw new IllegalArgumentException("Bookmark label cannot exceed 120 characters.");
        Member member = users.requireActiveMemberForUsername(username);
        DigitalTitle title = requireEligibleTitle(titleId);
        DigitalBookmark bookmark = new DigitalBookmark();
        bookmark.setMember(member);
        bookmark.setDigitalTitle(title);
        bookmark.setPageNumber(page);
        bookmark.setLabel(label == null || label.isBlank() ? null : label.trim());
        return bookmarks.save(bookmark);
    }

    @Transactional(readOnly = true)
    public List<DigitalBookmark> listEpub(String username, Long titleId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleEpubTitle(titleId);
        return bookmarks.findAllByMemberIdAndDigitalTitleIdAndLocationCfiIsNotNullOrderByCreatedAtAsc(member.getId(), titleId);
    }

    public DigitalBookmark createEpub(String username, Long titleId, String cfi, String label) {
        if (cfi == null || cfi.length() > 1000 || !cfi.matches("^epubcfi\\(.+\\)$")
                || cfi.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("A valid EPUB CFI location is required.");
        }
        if (label != null && label.trim().length() > 120) throw new IllegalArgumentException("Bookmark label cannot exceed 120 characters.");
        Member member = users.requireActiveMemberForUsername(username);
        DigitalTitle title = requireEligibleEpubTitle(titleId);
        DigitalBookmark bookmark = new DigitalBookmark();
        bookmark.setMember(member);
        bookmark.setDigitalTitle(title);
        bookmark.setPageNumber(1);
        bookmark.setLocationCfi(cfi);
        bookmark.setLabel(label == null || label.isBlank() ? null : label.trim());
        return bookmarks.save(bookmark);
    }

    private DigitalTitle requireEligibleEpubTitle(Long titleId) {
        DigitalTitle title = titles.getActive(titleId);
        if (title.getRightsReviewStatus() != DigitalTitle.RightsReviewStatus.APPROVED
                || title.getFormat() != DigitalTitle.Format.EPUB
                || (title.getRightsStatus() != DigitalTitle.RightsStatus.PUBLIC_DOMAIN
                    && title.getRightsStatus() != DigitalTitle.RightsStatus.OPEN_ACCESS)
                || title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()
                || title.getStorageKey() == null || title.getStorageKey().isBlank()
                || !"application/epub+zip".equals(title.getStoredContentType())
                || title.getStoredContentLength() == null || title.getStoredContentLength() <= 0) {
            throw new IllegalStateException("EPUB bookmarks are unavailable until an authorized EPUB is stored.");
        }
        return title;
    }

    public void deleteEpub(String username, Long titleId, Long bookmarkId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleEpubTitle(titleId);
        DigitalBookmark bookmark = bookmarks.findByIdAndMemberIdAndDigitalTitleId(bookmarkId, member.getId(), titleId)
                .filter(item -> item.getLocationCfi() != null)
                .orElseThrow(() -> new IllegalArgumentException("Bookmark was not found."));
        bookmarks.delete(bookmark);
    }

    public void delete(String username, Long titleId, Long bookmarkId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleTitle(titleId);
        DigitalBookmark bookmark = bookmarks.findByIdAndMemberIdAndDigitalTitleId(
                        bookmarkId, member.getId(), titleId)
                .filter(item -> item.getLocationCfi() == null)
                .orElseThrow(() -> new IllegalArgumentException("Bookmark was not found."));
        bookmarks.delete(bookmark);
    }

    private DigitalTitle requireEligibleTitle(Long titleId) {
        DigitalTitle title = titles.getActive(titleId);
        if (title.getRightsReviewStatus() != DigitalTitle.RightsReviewStatus.APPROVED
                || title.getFormat() != DigitalTitle.Format.PDF
                || (title.getRightsStatus() != DigitalTitle.RightsStatus.PUBLIC_DOMAIN
                    && title.getRightsStatus() != DigitalTitle.RightsStatus.OPEN_ACCESS)
                || title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()
                || title.getStorageKey() == null || title.getStorageKey().isBlank()
                || !"application/pdf".equals(title.getStoredContentType())
                || title.getStoredContentLength() == null || title.getStoredContentLength() <= 0) {
            throw new IllegalStateException("Bookmarks are unavailable until an authorized PDF is stored.");
        }
        return title;
    }
}
