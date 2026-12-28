package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.dto.DigitalTitleRequest;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.Objects;

@Service
@RequiredArgsConstructor
@Transactional
public class DigitalTitleService {
    private final DigitalTitleRepository digitalTitles;
    private final BookRepository books;

    @Transactional(readOnly = true)
    public Page<DigitalTitle> search(String term, Pageable pageable) {
        return digitalTitles.searchActive(term == null ? "" : term.trim(), pageable);
    }

    @Transactional(readOnly = true)
    public DigitalTitle getActive(Long id) {
        return digitalTitles.findById(id).filter(DigitalTitle::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
    }

    public DigitalTitle create(DigitalTitleRequest request) {
        DigitalTitle title = new DigitalTitle();
        apply(title, request);
        return digitalTitles.save(title);
    }

    public DigitalTitle update(Long id, DigitalTitleRequest request) {
        DigitalTitle title = digitalTitles.findById(id).filter(DigitalTitle::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
        apply(title, request);
        return digitalTitles.save(title);
    }

    public void archive(Long id) {
        DigitalTitle title = digitalTitles.findById(id).filter(DigitalTitle::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
        title.setActive(false);
        digitalTitles.save(title);
    }

    private void apply(DigitalTitle title, DigitalTitleRequest request) {
        boolean rightsChanged = title.getId() == null
                || title.getRightsStatus() != request.getRightsStatus()
                || title.getFormat() != request.getFormat()
                || !Objects.equals(title.getTitle(), request.getTitle().trim())
                || !Objects.equals(title.getAuthor(), request.getAuthor().trim())
                || !Objects.equals(blankToNull(title.getRightsEvidenceUrl()), blankToNull(request.getRightsEvidenceUrl()))
                || !Objects.equals(title.getLoanPeriodDays(), request.getLoanPeriodDays())
                || !Objects.equals(title.getMaxConcurrentReaders(), request.getMaxConcurrentReaders());
        if (request.getRightsEvidenceUrl() == null || request.getRightsEvidenceUrl().isBlank()) {
            throw new IllegalArgumentException("Rights evidence URL is required before a digital title can be catalogued.");
        }
        validateHttps(request.getRightsEvidenceUrl(), "Rights evidence URL");
        validateHttps(request.getExternalUrl(), "External URL");
        if (request.getFormat() == DigitalTitle.Format.EXTERNAL_LINK
                && (request.getExternalUrl() == null || request.getExternalUrl().isBlank())) {
            throw new IllegalArgumentException("External URL is required for an external-link title.");
        }
        if (request.getFormat() != DigitalTitle.Format.EXTERNAL_LINK
                && request.getExternalUrl() != null && !request.getExternalUrl().isBlank()) {
            throw new IllegalArgumentException("External URL is only allowed for external-link titles.");
        }
        boolean loanControlled = request.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_LICENSED
                || request.getRightsStatus() == DigitalTitle.RightsStatus.LIBRARY_OWNED;
        if (loanControlled && (request.getLoanPeriodDays() == null || request.getLoanPeriodDays() < 1
                || request.getLoanPeriodDays() > 3650 || request.getMaxConcurrentReaders() == null
                || request.getMaxConcurrentReaders() < 1 || request.getMaxConcurrentReaders() > 1000)) {
            throw new IllegalArgumentException("Licensed and library-owned titles require a loan period (1–3650 days) and a concurrent-reader limit (1–1000).");
        }
        if (!loanControlled && (request.getLoanPeriodDays() != null || request.getMaxConcurrentReaders() != null)) {
            throw new IllegalArgumentException("Loan policy values are only valid for licensed or library-owned titles.");
        }

        if (request.getRightsStatus() == DigitalTitle.RightsStatus.LINK_ONLY
                && request.getFormat() != DigitalTitle.Format.EXTERNAL_LINK) {
            throw new IllegalArgumentException("LINK_ONLY rights require the EXTERNAL_LINK format.");
        }
        if (request.getRightsStatus() != DigitalTitle.RightsStatus.LINK_ONLY
                && request.getFormat() == DigitalTitle.Format.EXTERNAL_LINK) {
            throw new IllegalArgumentException("External links must use LINK_ONLY rights status.");
        }

        Book linkedBook = null;
        if (request.getBookId() != null) {
            linkedBook = books.findById(request.getBookId())
                    .orElseThrow(() -> new IllegalArgumentException("Linked physical book was not found."));
        }
        title.setBook(linkedBook);
        title.setTitle(request.getTitle().trim());
        title.setAuthor(request.getAuthor().trim());
        title.setDescription(blankToNull(request.getDescription()));
        title.setLanguage(blankToNull(request.getLanguage()));
        title.setFormat(request.getFormat());
        title.setRightsStatus(request.getRightsStatus());
        title.setRightsEvidenceUrl(blankToNull(request.getRightsEvidenceUrl()));
        title.setLoanPeriodDays(request.getLoanPeriodDays());
        title.setMaxConcurrentReaders(request.getMaxConcurrentReaders());
        if (rightsChanged) {
            title.setRightsReviewStatus(DigitalTitle.RightsReviewStatus.PENDING);
            title.setRightsReviewedBy(null);
            title.setRightsReviewedAt(null);
            title.setRightsReviewNotes(null);
        }
        title.setExternalUrl(blankToNull(request.getExternalUrl()));
    }

    private void validateHttps(String value, String label) {
        if (value == null || value.isBlank()) return;
        try {
            URI uri = URI.create(value.trim());
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getUserInfo() != null) {
                throw new IllegalArgumentException(label + " must be a valid HTTPS URL.");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(label + " must be a valid HTTPS URL.");
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}