package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalReadingProgress;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.DigitalReadingProgressRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class DigitalReadingProgressService {
    private static final int MAX_PAGE_NUMBER = 100000;
    private final LibraryUserService users;
    private final DigitalTitleService titles;
    private final DigitalReadingProgressRepository progress;

    @Transactional(readOnly = true)
    public int getPage(String username, Long titleId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleTitle(titleId);
        return progress.findByMemberIdAndDigitalTitleId(member.getId(), titleId)
                .map(DigitalReadingProgress::getPageNumber).orElse(1);
    }

    public int savePage(String username, Long titleId, int page) {
        if (page < 1 || page > MAX_PAGE_NUMBER) throw new IllegalArgumentException("Page number must be between 1 and 100000.");
        Member member = users.requireActiveMemberForUsername(username);
        DigitalTitle title = requireEligibleTitle(titleId);
        DigitalReadingProgress entry = progress.findByMemberIdAndDigitalTitleId(member.getId(), titleId)
                .orElseGet(DigitalReadingProgress::new);
        entry.setMember(member);
        entry.setDigitalTitle(title);
        entry.setPageNumber(page);
        return progress.save(entry).getPageNumber();
    }

    @Transactional(readOnly = true)
    public String getEpubLocation(String username, Long titleId) {
        Member member = users.requireActiveMemberForUsername(username);
        requireEligibleEpubTitle(titleId);
        return progress.findByMemberIdAndDigitalTitleId(member.getId(), titleId)
                .map(DigitalReadingProgress::getLocationCfi).orElse(null);
    }

    public String saveEpubLocation(String username, Long titleId, String cfi) {
        String normalized = validateEpubCfi(cfi);
        Member member = users.requireActiveMemberForUsername(username);
        DigitalTitle title = requireEligibleEpubTitle(titleId);
        DigitalReadingProgress entry = progress.findByMemberIdAndDigitalTitleId(member.getId(), titleId)
                .orElseGet(DigitalReadingProgress::new);
        entry.setMember(member);
        entry.setDigitalTitle(title);
        entry.setLocationCfi(normalized);
        return progress.save(entry).getLocationCfi();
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
            throw new IllegalStateException("EPUB progress is unavailable until an authorized EPUB is stored.");
        }
        return title;
    }

    private String validateEpubCfi(String cfi) {
        if (cfi == null || cfi.length() > 1000 || !cfi.matches("^epubcfi\\(.+\\)$")
                || cfi.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("A valid EPUB CFI location is required.");
        }
        return cfi;
    }

    private DigitalTitle requireEligibleTitle(Long titleId) {
        DigitalTitle title = titles.getActive(titleId);
        // Reading progress is available only when a PDF can actually be streamed.
        if (title.getRightsReviewStatus() != DigitalTitle.RightsReviewStatus.APPROVED
                || title.getFormat() != DigitalTitle.Format.PDF
                || (title.getRightsStatus() != DigitalTitle.RightsStatus.PUBLIC_DOMAIN
                    && title.getRightsStatus() != DigitalTitle.RightsStatus.OPEN_ACCESS)
                || title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()
                || title.getStorageKey() == null || title.getStorageKey().isBlank()
                || !"application/pdf".equals(title.getStoredContentType())
                || title.getStoredContentLength() == null || title.getStoredContentLength() <= 0) {
            throw new IllegalStateException("Reading progress is unavailable until an authorized PDF is stored.");
        }
        return title;
    }
}
