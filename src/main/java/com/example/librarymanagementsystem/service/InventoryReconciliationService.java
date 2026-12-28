package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.exception.ResourceNotFoundException;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.model.InventoryReconciliation;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.InventoryReconciliationRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Reconciliation counts available shelf copies, not all owned copies. Applying
 * the variance to both total and available stock preserves outstanding loans
 * and reservations as allocated inventory.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class InventoryReconciliationService {
    private final BookRepository bookRepository;
    private final InventoryReconciliationRepository reconciliationRepository;
    private final InventoryService inventoryService;
    private final AuditService auditService;

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public InventoryReconciliation createDraft(Long bookId, int countedAvailable,
            String reason, String actor) {
        validateActor(actor);
        validateReason(reason);
        if (countedAvailable < 0) {
            throw new IllegalArgumentException("Counted shelf copies cannot be negative.");
        }
        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id: " + bookId));

        int total = safe(book.getTotalCopies());
        int available = safe(book.getAvailableCopies());
        InventoryReconciliation reconciliation = new InventoryReconciliation();
        reconciliation.setBook(book);
        reconciliation.setTotalAtCount(total);
        reconciliation.setAvailableAtCount(available);
        reconciliation.setCountedAvailable(countedAvailable);
        reconciliation.setVariance(Math.subtractExact(countedAvailable, available));
        reconciliation.setReason(reason.trim());
        reconciliation.setStatus(InventoryReconciliation.Status.DRAFT);
        reconciliation.setCreatedBy(actor.trim());

        InventoryReconciliation saved = reconciliationRepository.save(reconciliation);
        auditService.record("RECONCILIATION_DRAFT", "INVENTORY_RECONCILIATION", saved.getId(),
                null, "bookId=" + bookId + ",availableAtCount=" + available
                        + ",countedAvailable=" + countedAvailable + ",variance=" + saved.getVariance());
        return saved;
    }

    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public InventoryReconciliation submit(Long id, String actor) {
        validateActor(actor);
        InventoryReconciliation reconciliation = lock(id);
        requireStatus(reconciliation, InventoryReconciliation.Status.DRAFT);
        reconciliation.setStatus(InventoryReconciliation.Status.SUBMITTED);
        reconciliation.setSubmittedBy(actor.trim());
        reconciliation.setSubmittedAt(LocalDateTime.now());
        InventoryReconciliation saved = reconciliationRepository.save(reconciliation);
        auditService.record("RECONCILIATION_SUBMITTED", "INVENTORY_RECONCILIATION", id,
                "status=DRAFT", "status=SUBMITTED,submittedBy=" + actor.trim());
        return saved;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public InventoryReconciliation approve(Long id, String actor) {
        validateActor(actor);
        InventoryReconciliation reconciliation = lock(id);
        requireStatus(reconciliation, InventoryReconciliation.Status.SUBMITTED);

        Long bookId = reconciliation.getBook().getId();
        Book currentBook = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id: " + bookId));
        if (safe(currentBook.getTotalCopies()) != reconciliation.getTotalAtCount()
                || safe(currentBook.getAvailableCopies()) != reconciliation.getAvailableAtCount()) {
            throw new IllegalStateException(
                    "Catalogue stock changed after this count. Reject this reconciliation and record a fresh count.");
        }

        int variance = reconciliation.getVariance();
        if (variance != 0) {
            InventoryMovement movement = inventoryService.adjustStock(bookId, variance,
                    InventoryMovement.Reason.CORRECTION, actor.trim(),
                    "Reconciliation #" + reconciliation.getId());
            reconciliation.setInventoryMovement(movement);
        }
        reconciliation.setStatus(InventoryReconciliation.Status.APPROVED);
        reconciliation.setReviewedBy(actor.trim());
        reconciliation.setReviewedAt(LocalDateTime.now());
        InventoryReconciliation saved = reconciliationRepository.save(reconciliation);
        auditService.record("RECONCILIATION_APPROVED", "INVENTORY_RECONCILIATION", id,
                "status=SUBMITTED,variance=" + variance,
                "status=APPROVED,reviewedBy=" + actor.trim()
                        + ",movementId=" + (saved.getInventoryMovement() == null ? "none"
                        : saved.getInventoryMovement().getId()));
        return saved;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public InventoryReconciliation reject(Long id, String actor, String reviewComment) {
        validateActor(actor);
        if (reviewComment == null || reviewComment.isBlank() || reviewComment.trim().length() > 500) {
            throw new IllegalArgumentException("A rejection comment of 1 to 500 characters is required.");
        }
        InventoryReconciliation reconciliation = lock(id);
        requireStatus(reconciliation, InventoryReconciliation.Status.SUBMITTED);
        reconciliation.setStatus(InventoryReconciliation.Status.REJECTED);
        reconciliation.setReviewedBy(actor.trim());
        reconciliation.setReviewComment(reviewComment.trim());
        reconciliation.setReviewedAt(LocalDateTime.now());
        InventoryReconciliation saved = reconciliationRepository.save(reconciliation);
        auditService.record("RECONCILIATION_REJECTED", "INVENTORY_RECONCILIATION", id,
                "status=SUBMITTED", "status=REJECTED,reviewedBy=" + actor.trim()
                        + ",comment=" + reviewComment.trim());
        return saved;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public Page<InventoryReconciliation> findAll(Pageable pageable) {
        return reconciliationRepository.findAllByOrderByCreatedAtDescIdDesc(pageable);
    }

    @Transactional(readOnly = true)
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public InventoryReconciliation findById(Long id) {
        return reconciliationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory reconciliation not found: " + id));
    }

    private InventoryReconciliation lock(Long id) {
        return reconciliationRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Inventory reconciliation not found: " + id));
    }

    private void requireStatus(InventoryReconciliation reconciliation, InventoryReconciliation.Status expected) {
        if (reconciliation.getStatus() != expected) {
            throw new IllegalStateException("Only " + expected + " reconciliations can be processed.");
        }
    }

    private void validateActor(String actor) {
        if (actor == null || actor.isBlank() || actor.trim().length() > 120) {
            throw new IllegalArgumentException("A valid recording staff member is required.");
        }
    }

    private void validateReason(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().length() > 500) {
            throw new IllegalArgumentException("A reconciliation reason of 1 to 500 characters is required.");
        }
    }

    private int safe(Integer value) { return value == null ? 0 : value; }
}
