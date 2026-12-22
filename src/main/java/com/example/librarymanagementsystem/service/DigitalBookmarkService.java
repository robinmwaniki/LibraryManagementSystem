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
    private final LibraryUserService users;
    private final DigitalTitleService titles;
    private final DigitalBookmarkRepository bookmarks;

    @Transactional(readOnly = true)
    public List<DigitalBookmark> list(String username, Long titleId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleTitle(titleId);
        return bookmarks.findAllByMemberIdAndDigitalTitleIdOrderByPageNumberAsc(member.getId(), titleId);
    }

    public DigitalBookmark create(String username, Long titleId, int page, String label) {
        if (page < 1) throw new IllegalArgumentException("Page number must be positive.");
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

    public void delete(String username, Long bookmarkId) {
        Member member = users.requireActiveMemberForUsername(username);
        DigitalBookmark bookmark = bookmarks.findByIdAndMemberId(bookmarkId, member.getId())
                .orElseThrow(() -> new IllegalArgumentException("Bookmark was not found."));
        bookmarks.delete(bookmark);
    }

    private DigitalTitle requireEligibleTitle(Long titleId) {
        DigitalTitle title = titles.getActive(titleId);
        if (title.getFormat() == DigitalTitle.Format.EXTERNAL_LINK ||
                (title.getRightsStatus() != DigitalTitle.RightsStatus.PUBLIC_DOMAIN &&
                 title.getRightsStatus() != DigitalTitle.RightsStatus.OPEN_ACCESS)) {
            throw new IllegalStateException("Bookmarks are unavailable for this title.");
        }
        return title;
    }
}