package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalReadingProgress;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.LibraryUser;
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
    private final DigitalLoanService loans;

    @Transactional(readOnly = true)
    public int getPage(String username, Long titleId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        requireEligibleTitle(username, titleId, DigitalTitle.Format.PDF);
        return progress.findByLibraryUserIdAndDigitalTitleId(account.getId(), titleId)
                .map(DigitalReadingProgress::getPageNumber).orElse(1);
    }

    public int savePage(String username, Long titleId, int page) {
        if (page < 1 || page > MAX_PAGE_NUMBER) {
            throw new IllegalArgumentException("Page number must be between 1 and 100000.");
        }
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        DigitalTitle title = requireEligibleTitle(username, titleId, DigitalTitle.Format.PDF);
        DigitalReadingProgress entry = progress.findByLibraryUserIdAndDigitalTitleId(account.getId(), titleId)
                .orElseGet(DigitalReadingProgress::new);
        entry.setLibraryUser(account);
        entry.setMember(account.getMember());
        entry.setDigitalTitle(title);
        entry.setPageNumber(page);
        return progress.save(entry).getPageNumber();
    }

    @Transactional(readOnly = true)
    public String getEpubLocation(String username, Long titleId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        requireEligibleTitle(username, titleId, DigitalTitle.Format.EPUB);
        return progress.findByLibraryUserIdAndDigitalTitleId(account.getId(), titleId)
                .map(DigitalReadingProgress::getLocationCfi).orElse(null);
    }

    public String saveEpubLocation(String username, Long titleId, String cfi) {
        String normalized = validateEpubCfi(cfi);
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        DigitalTitle title = requireEligibleTitle(username, titleId, DigitalTitle.Format.EPUB);
        DigitalReadingProgress entry = progress.findByLibraryUserIdAndDigitalTitleId(account.getId(), titleId)
                .orElseGet(DigitalReadingProgress::new);
        entry.setLibraryUser(account);
        entry.setMember(account.getMember());
        entry.setDigitalTitle(title);
        entry.setLocationCfi(normalized);
        return progress.save(entry).getLocationCfi();
    }

    private DigitalTitle requireEligibleTitle(String username, Long titleId, DigitalTitle.Format expectedFormat) {
        DigitalTitle title = titles.getActive(titleId);
        if (title.getRightsReviewStatus() != DigitalTitle.RightsReviewStatus.APPROVED
                || title.getFormat() != expectedFormat
                || title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()
                || title.getStorageKey() == null || title.getStorageKey().isBlank()
                || title.getStoredContentLength() == null || title.getStoredContentLength() <= 0) {
            throw new IllegalStateException("Reading progress is unavailable until an authorized digital file is stored.");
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
        throw new IllegalStateException("Reading progress is unavailable for this title's access policy.");
    }

    private String validateEpubCfi(String cfi) {
        if (cfi == null || cfi.length() > 1000 || !cfi.matches("^epubcfi\\(.+\\)$")
                || cfi.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("A valid EPUB CFI location is required.");
        }
        return cfi;
    }
}
