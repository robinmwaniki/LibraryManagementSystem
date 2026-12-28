package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class DigitalRightsReviewService {
    private final DigitalTitleRepository titles;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public Page<DigitalTitle> queue(DigitalTitle.RightsReviewStatus status, Pageable pageable) {
        return titles.findAllByActiveTrueAndRightsReviewStatusOrderByCreatedAtAsc(
                status == null ? DigitalTitle.RightsReviewStatus.PENDING : status, pageable);
    }

    public DigitalTitle review(Long titleId, DigitalTitle.RightsReviewStatus decision,
                               String notes, String reviewer) {
        if (decision == null || decision == DigitalTitle.RightsReviewStatus.PENDING) {
            throw new IllegalArgumentException("Choose APPROVED or REJECTED for a rights-review decision.");
        }
        if (reviewer == null || reviewer.isBlank() || reviewer.trim().length() > 120) {
            throw new IllegalArgumentException("An authenticated reviewer is required.");
        }
        String normalizedNotes = notes == null || notes.isBlank() ? null : notes.trim();
        if (normalizedNotes != null && normalizedNotes.length() > 1000) {
            throw new IllegalArgumentException("Rights-review notes cannot exceed 1000 characters.");
        }
        if (decision == DigitalTitle.RightsReviewStatus.REJECTED
                && (normalizedNotes == null || normalizedNotes.isBlank())) {
            throw new IllegalArgumentException("A reason is required when rejecting rights evidence.");
        }

        DigitalTitle title = titles.findById(titleId).filter(DigitalTitle::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
        if (decision == DigitalTitle.RightsReviewStatus.APPROVED
                && (title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank())) {
            throw new IllegalStateException("Rights evidence must be recorded before approval.");
        }

        DigitalTitle.RightsReviewStatus previous = title.getRightsReviewStatus();
        title.setRightsReviewStatus(decision);
        title.setRightsReviewedBy(reviewer.trim());
        title.setRightsReviewedAt(LocalDateTime.now());
        title.setRightsReviewNotes(normalizedNotes);
        DigitalTitle saved = titles.save(title);
        audit.record(decision == DigitalTitle.RightsReviewStatus.APPROVED
                        ? "DIGITAL_RIGHTS_APPROVED" : "DIGITAL_RIGHTS_REJECTED",
                "DIGITAL_TITLE", titleId, "reviewStatus=" + previous,
                "reviewStatus=" + decision + ",reviewer=" + reviewer.trim());
        return saved;
    }
}
