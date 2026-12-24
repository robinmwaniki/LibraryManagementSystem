package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.exception.ResourceNotFoundException;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.BorrowingRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional
public class BorrowingService {
    private final BorrowingRepository borrowingRepository;
    private final BookRepository bookRepository;
    private final MemberRepository memberRepository;
    private final LibrarySettingsService librarySettingsService;
    private final ReservationService reservationService;
    private AuditService auditService;

    @Autowired(required = false)
    public void setAuditService(AuditService auditService) { this.auditService = auditService; }

    @CacheEvict(cacheNames = "catalogueSearch", allEntries = true)
    public BorrowingRecord borrowBook(Long bookId, Long memberId) {
        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found"));
        Member member = memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found"));

        if (member.getStatus() != Member.MembershipStatus.ACTIVE) {
            throw new IllegalStateException("Member is not active.");
        }
        if (book.getAvailableCopies() == null || book.getAvailableCopies() <= 0) {
            throw new IllegalStateException("No copies of this book are available.");
        }

        long activeBorrowings = borrowingRepository.countActiveBorrowingsByMemberId(memberId);
        int maximumAllowed = member.getMaxBooksAllowed() == null ? 5 : member.getMaxBooksAllowed();
        if (activeBorrowings >= maximumAllowed) {
            throw new IllegalStateException("Member has reached the maximum borrowing limit.");
        }

        LocalDateTime borrowedAt = LocalDateTime.now();
        int loanPeriodDays = librarySettingsService.getSettings().getLoanPeriodDays();
        BorrowingRecord record = new BorrowingRecord();
        record.setBook(book);
        record.setMember(member);
        record.setBorrowDate(borrowedAt);
        record.setDueDate(borrowedAt.plusDays(loanPeriodDays));
        record.setStatus(BorrowingRecord.BorrowStatus.BORROWED);

        book.setAvailableCopies(book.getAvailableCopies() - 1);
        bookRepository.save(book);
        BorrowingRecord saved = borrowingRepository.save(record);
        audit("BORROW", saved.getId(), null, borrowingSummary(saved));
        return saved;
    }

    public BorrowingRecord renewBook(Long borrowingId) {
        BorrowingRecord record = borrowingRepository.findByIdForUpdate(borrowingId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrowing record not found"));

        if (record.getStatus() != BorrowingRecord.BorrowStatus.BORROWED) {
            throw new IllegalStateException("Only active loans can be renewed.");
        }
        String before = borrowingSummary(record);
        LocalDateTime now = LocalDateTime.now();
        if (record.getDueDate() == null || record.getDueDate().isBefore(now)) {
            throw new IllegalStateException("Overdue loans cannot be renewed. Return the book and settle any applicable fine.");
        }
        int renewalCount = record.getRenewalCount() == null ? 0 : record.getRenewalCount();
        if (renewalCount >= 1) {
            throw new IllegalStateException("This loan has already been renewed.");
        }

        int loanPeriodDays = librarySettingsService.getSettings().getLoanPeriodDays();
        record.setDueDate(record.getDueDate().plusDays(loanPeriodDays));
        record.setRenewalCount(renewalCount + 1);
        BorrowingRecord saved = borrowingRepository.save(record);
        audit("RENEW", saved.getId(), before, borrowingSummary(saved));
        return saved;
    }

    /** Renew only after verifying the loan belongs to the authenticated member. */
    public BorrowingRecord renewBookForMember(Long borrowingId, Long memberId) {
        BorrowingRecord record = borrowingRepository.findByIdForUpdate(borrowingId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrowing record not found"));
        if (record.getMember() == null || !record.getMember().getId().equals(memberId)) {
            throw new ResourceNotFoundException("Borrowing record not found");
        }
        return renewBook(borrowingId);
    }

    @CacheEvict(cacheNames = "catalogueSearch", allEntries = true)
    public BorrowingRecord returnBook(Long borrowingId) {
        BorrowingRecord record = borrowingRepository.findByIdForUpdate(borrowingId)
                .orElseThrow(() -> new ResourceNotFoundException("Borrowing record not found"));

        if (record.getStatus() == BorrowingRecord.BorrowStatus.RETURNED) {
            throw new IllegalStateException("Book has already been returned.");
        }

        String before = borrowingSummary(record);
        LocalDateTime returnedAt = LocalDateTime.now();
        record.setReturnDate(returnedAt);
        record.setStatus(BorrowingRecord.BorrowStatus.RETURNED);

        if (record.getDueDate() != null && returnedAt.toLocalDate().isAfter(record.getDueDate().toLocalDate())) {
            long daysLate = ChronoUnit.DAYS.between(record.getDueDate().toLocalDate(), returnedAt.toLocalDate());
            var settings = librarySettingsService.getSettings();
            BigDecimal fine = BigDecimal.valueOf(settings.getFinePerDay())
                    .multiply(BigDecimal.valueOf(daysLate))
                    .setScale(2, RoundingMode.HALF_UP);
            if (settings.getMaxFine() != null) {
                fine = fine.min(BigDecimal.valueOf(settings.getMaxFine()).setScale(2, RoundingMode.HALF_UP));
            }
            record.setFine(fine.doubleValue());
        } else {
            record.setFine(0.0);
        }

        Book book = bookRepository.findByIdForUpdate(record.getBook().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Book not found for this borrowing record"));
        int available = book.getAvailableCopies() == null ? 0 : book.getAvailableCopies();
        int total = book.getTotalCopies() == null ? 0 : book.getTotalCopies();
        if (available >= total) {
            throw new IllegalStateException("Inventory is already at its maximum recorded quantity.");
        }
        book.setAvailableCopies(available + 1);
        bookRepository.save(book);

        reservationService.allocateWaitingReservations(book.getId());
        BorrowingRecord saved = borrowingRepository.save(record);
        audit("RETURN", saved.getId(), before, borrowingSummary(saved));
        return saved;
    }

    private void audit(String action, Long id, String before, String after) {
        if (auditService != null) auditService.record(action, "BORROWING", id, before, after);
    }

    private String borrowingSummary(BorrowingRecord record) {
        return "bookId=" + (record.getBook() == null ? "unknown" : record.getBook().getId())
                + ",memberId=" + (record.getMember() == null ? "unknown" : record.getMember().getId())
                + ",status=" + record.getStatus() + ",dueDate=" + record.getDueDate()
                + ",fine=" + record.getFine();
    }

    @Transactional(readOnly = true)
    public Page<BorrowingRecord> searchBorrowings(BorrowingRecord.BorrowStatus status, boolean overdueOnly,
            Long memberId, LocalDateTime fromDate, LocalDateTime toDateExclusive, Pageable pageable) {
        Specification<BorrowingRecord> specification = (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (status != null) {
                predicates.add(criteriaBuilder.equal(root.get("status"), status));
            }
            if (overdueOnly) {
                predicates.add(criteriaBuilder.equal(
                        root.get("status"), BorrowingRecord.BorrowStatus.BORROWED));
                predicates.add(criteriaBuilder.lessThan(
                        root.<LocalDateTime>get("dueDate"), LocalDateTime.now()));
            }
            if (memberId != null) {
                predicates.add(criteriaBuilder.equal(root.get("member").get("id"), memberId));
            }
            if (fromDate != null) {
                predicates.add(criteriaBuilder.greaterThanOrEqualTo(
                        root.<LocalDateTime>get("borrowDate"), fromDate));
            }
            if (toDateExclusive != null) {
                predicates.add(criteriaBuilder.lessThan(
                        root.<LocalDateTime>get("borrowDate"), toDateExclusive));
            }
            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
        return borrowingRepository.findAll(specification, pageable);
    }

    @Transactional(readOnly = true)
    public Page<BorrowingRecord> searchMemberHistory(Long memberId, BorrowingRecord.BorrowStatus status,
            LocalDateTime fromDate, LocalDateTime toDateExclusive, Pageable pageable) {
        return borrowingRepository.searchMemberHistory(memberId, status, fromDate, toDateExclusive, pageable);
    }

    @Transactional(readOnly = true)
    public List<BorrowingRecord> getMemberBorrowingHistory(Long memberId) {
        return borrowingRepository.findByMemberId(memberId);
    }

    @Transactional(readOnly = true)
    public List<BorrowingRecord> getActiveBorrowingsByMember(Long memberId) {
        return borrowingRepository.findActiveBorrowingsByMemberId(memberId);
    }

    @Transactional(readOnly = true)
    public List<BorrowingRecord> getOverdueBorrowings() {
        return borrowingRepository.findOverdueBorrowings();
    }

    @Transactional(readOnly = true)
    public BorrowingRecord getBorrowingById(Long id) {
        return borrowingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Borrowing record not found"));
    }

    @Transactional(readOnly = true)
    public List<BorrowingRecord> getAllBorrowings() {
        return borrowingRepository.findAll();
    }

    @Transactional(readOnly = true)
    public long countOverdueBorrowings() {
        return borrowingRepository.countOverdueBorrowings();
    }
}
