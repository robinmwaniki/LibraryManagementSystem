package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.exception.ResourceNotFoundException;
import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.InventoryMovementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional
public class InventoryService {
    private final BookRepository bookRepository;
    private final InventoryMovementRepository movementRepository;
    private AuditService auditService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAuditService(AuditService auditService) { this.auditService = auditService; }

    @CacheEvict(cacheNames = {"catalogueSearch", "catalogueCategories"}, allEntries = true)
    public InventoryMovement adjustStock(Long bookId, int quantityDelta,
            InventoryMovement.Reason reason, String actor, String reference) {
        if (quantityDelta == 0) throw new IllegalArgumentException("Quantity adjustment cannot be zero.");
        if (reason == null) throw new IllegalArgumentException("Select an inventory adjustment reason.");
        if (actor == null || actor.isBlank() || actor.length() > 120) {
            throw new IllegalArgumentException("A valid recording staff member is required.");
        }
        String normalizedReference = reference == null || reference.isBlank() ? null : reference.trim();
        if (normalizedReference != null && normalizedReference.length() > 500) {
            throw new IllegalArgumentException("Reference must be 500 characters or fewer.");
        }
        validateReasonDirection(quantityDelta, reason);

        Book book = bookRepository.findByIdForUpdate(bookId)
                .orElseThrow(() -> new ResourceNotFoundException("Book not found with id: " + bookId));
        int totalBefore = safe(book.getTotalCopies());
        int availableBefore = safe(book.getAvailableCopies());
        int allocated = totalBefore - availableBefore;
        final int totalAfter;
        final int availableAfter;
        try {
            totalAfter = Math.addExact(totalBefore, quantityDelta);
            availableAfter = Math.addExact(availableBefore, quantityDelta);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Inventory adjustment exceeds supported stock limits.");
        }
        if (totalAfter < 0 || availableAfter < 0) {
            throw new IllegalArgumentException("Adjustment would remove stock that is already borrowed or reserved.");
        }
        if (totalAfter < allocated) {
            throw new IllegalArgumentException("Total stock cannot fall below borrowed and reserved copies (" + allocated + ").");
        }

        book.setTotalCopies(totalAfter);
        book.setAvailableCopies(availableAfter);
        bookRepository.save(book);

        InventoryMovement movement = new InventoryMovement();
        movement.setBook(book);
        movement.setQuantityDelta(quantityDelta);
        movement.setTotalBefore(totalBefore);
        movement.setTotalAfter(totalAfter);
        movement.setAvailableBefore(availableBefore);
        movement.setAvailableAfter(availableAfter);
        movement.setReason(reason);
        movement.setActor(actor.trim());
        movement.setReference(normalizedReference);
        movement.setOccurredAt(LocalDateTime.now());
        InventoryMovement saved = movementRepository.save(movement);
        if (auditService != null) {
            auditService.record("INVENTORY_ADJUSTMENT", "BOOK", bookId,
                    "total=" + totalBefore + ",available=" + availableBefore,
                    "total=" + totalAfter + ",available=" + availableAfter
                            + ",delta=" + quantityDelta + ",reason=" + reason);
        }
        return saved;
    }

    @Transactional(readOnly = true)
    public Page<InventoryMovement> getMovementHistory(Long bookId, Pageable pageable) {
        if (!bookRepository.existsById(bookId)) {
            throw new ResourceNotFoundException("Book not found with id: " + bookId);
        }
        return movementRepository.findByBookIdOrderByOccurredAtDescIdDesc(bookId, pageable);
    }

    private void validateReasonDirection(int delta, InventoryMovement.Reason reason) {
        if ((reason == InventoryMovement.Reason.PURCHASE
                || reason == InventoryMovement.Reason.DONATION
                || reason == InventoryMovement.Reason.FOUND) && delta < 0) {
            throw new IllegalArgumentException(reason + " adjustments must add stock.");
        }
        if ((reason == InventoryMovement.Reason.LOST
                || reason == InventoryMovement.Reason.DAMAGED) && delta > 0) {
            throw new IllegalArgumentException(reason + " adjustments must remove stock.");
        }
    }

    private int safe(Integer value) { return value == null ? 0 : value; }
}
