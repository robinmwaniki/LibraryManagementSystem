package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.DigitalLoan;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.DigitalLoanRepository;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class DigitalLoanService {
    private final DigitalLoanRepository loans;
    private final DigitalTitleRepository titles;
    private final LibraryUserService users;
    private final AuditService audit;

    public DigitalLoan borrow(String username, Long titleId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        Member member = account.getMember();
        DigitalTitle title = titles.findByIdForUpdate(titleId).filter(DigitalTitle::isActive)
                .orElseThrow(() -> new IllegalArgumentException("Digital title was not found."));
        requireLoanEligible(title);

        LocalDateTime now = LocalDateTime.now();
        long existingAccountLoans = loans.countActiveForUserAndTitle(titleId, account.getId(), now);
        long legacyMemberLoans = member == null ? 0
                : loans.countLegacyActiveForMemberAndTitle(titleId, member.getId(), now);
        if (existingAccountLoans + legacyMemberLoans > 0) {
            throw new IllegalStateException("You already have an active loan for this digital title.");
        }
        long activeLoans = loans.countActiveForTitle(titleId, now);
        if (activeLoans >= title.getMaxConcurrentReaders()) {
            throw new IllegalStateException("All licensed digital reading places are currently in use.");
        }

        DigitalLoan loan = new DigitalLoan();
        loan.setDigitalTitle(title);
        loan.setMember(member);
        loan.setLibraryUser(account);
        loan.setStatus(DigitalLoan.Status.ACTIVE);
        loan.setBorrowedAt(now);
        loan.setDueAt(now.plusDays(title.getLoanPeriodDays()));
        DigitalLoan saved = loans.save(loan);
        audit.record("DIGITAL_LOAN_CREATED", "DIGITAL_LOAN", saved.getId(), null,
                "titleId=" + titleId + ", userId=" + account.getId()
                        + (member == null ? "" : ", memberId=" + member.getId())
                        + ", dueAt=" + saved.getDueAt());
        return saved;
    }

    public DigitalLoan returnLoan(String username, Long loanId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        DigitalLoan loan = loans.findByIdForUpdate(loanId)
                .orElseThrow(() -> new IllegalArgumentException("Digital loan was not found."));
        boolean ownedByAccount = loan.getLibraryUser() != null
                ? loan.getLibraryUser().getId().equals(account.getId())
                : account.getMember() != null && loan.getMember() != null
                    && loan.getMember().getId().equals(account.getMember().getId());
        if (!ownedByAccount) {
            throw new IllegalArgumentException("Digital loan was not found.");
        }
        if (loan.getStatus() != DigitalLoan.Status.ACTIVE) {
            throw new IllegalStateException("This digital loan is already closed.");
        }
        loan.setStatus(DigitalLoan.Status.RETURNED);
        loan.setReturnedAt(LocalDateTime.now());
        DigitalLoan saved = loans.save(loan);
        audit.record("DIGITAL_LOAN_RETURNED", "DIGITAL_LOAN", saved.getId(), null,
                "titleId=" + loan.getDigitalTitle().getId() + ", userId=" + account.getId());
        return saved;
    }

    @Transactional(readOnly = true)
    public boolean hasActiveLoan(String username, Long titleId) {
        return activeLoan(username, titleId).isPresent();
    }

    @Transactional(readOnly = true)
    public Optional<DigitalLoan> activeLoan(String username, Long titleId) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        LocalDateTime now = LocalDateTime.now();
        Optional<DigitalLoan> accountLoan = loans.findActiveForUserAndTitle(titleId, account.getId(), now);
        if (accountLoan.isPresent() || account.getMember() == null) return accountLoan;
        return loans.findLegacyActiveForMemberAndTitle(titleId, account.getMember().getId(), now);
    }

    @Transactional(readOnly = true)
    public List<DigitalLoan> listActive(String username) {
        LibraryUser account = users.requireDigitalReaderAccountForUsername(username);
        LocalDateTime now = LocalDateTime.now();
        List<DigitalLoan> result = new java.util.ArrayList<>(loans.findActiveForUser(account.getId(), now));
        if (account.getMember() != null) {
            result.addAll(loans.findLegacyActiveForMember(account.getMember().getId(), now));
        }
        return result.stream().collect(java.util.stream.Collectors.toMap(
                DigitalLoan::getId, loan -> loan, (first, ignored) -> first,
                java.util.LinkedHashMap::new)).values().stream().toList();
    }

    @Transactional(readOnly = true)
    public void requireActiveLoan(String username, Long titleId) {
        if (username == null || username.isBlank() || !hasActiveLoan(username, titleId)) {
            throw new IllegalStateException("An active digital loan is required to read this licensed title.");
        }
    }

    private void requireLoanEligible(DigitalTitle title) {
        if (title.getRightsReviewStatus() != DigitalTitle.RightsReviewStatus.APPROVED
                || title.getRightsEvidenceUrl() == null || title.getRightsEvidenceUrl().isBlank()) {
            throw new IllegalStateException("Approved rights evidence is required before a licensed title can be borrowed.");
        }
        if (title.getRightsStatus() != DigitalTitle.RightsStatus.LIBRARY_LICENSED
                && title.getRightsStatus() != DigitalTitle.RightsStatus.LIBRARY_OWNED) {
            throw new IllegalStateException("Only licensed or library-owned titles use the digital loan workflow.");
        }
        if (title.getLoanPeriodDays() == null || title.getLoanPeriodDays() < 1 || title.getLoanPeriodDays() > 3650
                || title.getMaxConcurrentReaders() == null || title.getMaxConcurrentReaders() < 1 || title.getMaxConcurrentReaders() > 1000) {
            throw new IllegalStateException("A loan period and concurrent-reader limit must be configured for this title.");
        }
        if (title.getFormat() == DigitalTitle.Format.EXTERNAL_LINK
                || title.getStorageKey() == null || title.getStorageKey().isBlank()
                || title.getStoredContentType() == null || title.getStoredContentLength() == null
                || title.getStoredContentLength() < 1) {
            throw new IllegalStateException("A stored PDF or EPUB is required before this title can be borrowed.");
        }
        boolean validType = title.getFormat() == DigitalTitle.Format.PDF
                ? "application/pdf".equals(title.getStoredContentType())
                : "application/epub+zip".equals(title.getStoredContentType());
        if (!validType) throw new IllegalStateException("Stored content format does not match the digital title.");
    }
}
