package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.model.InventoryReconciliation;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.InventoryReconciliationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class InventoryReconciliationServiceTest {
    private final BookRepository books = mock(BookRepository.class);
    private final InventoryReconciliationRepository reconciliations = mock(InventoryReconciliationRepository.class);
    private final InventoryService inventory = mock(InventoryService.class);
    private final AuditService audit = mock(AuditService.class);
    private final InventoryReconciliationService service =
            new InventoryReconciliationService(books, reconciliations, inventory, audit);

    @Test
    void createsDraftFromLockedShelfBalanceAndComputesVariance() {
        Book book = book(11L, 10, 7);
        when(books.findByIdForUpdate(11L)).thenReturn(Optional.of(book));
        when(reconciliations.save(any())).thenAnswer(call -> call.getArgument(0));

        InventoryReconciliation result = service.createDraft(11L, 5, "Monthly physical shelf count", "librarian");

        assertEquals(10, result.getTotalAtCount());
        assertEquals(7, result.getAvailableAtCount());
        assertEquals(5, result.getCountedAvailable());
        assertEquals(-2, result.getVariance());
        assertEquals(InventoryReconciliation.Status.DRAFT, result.getStatus());
        assertEquals("librarian", result.getCreatedBy());
        verify(audit).record(eq("RECONCILIATION_DRAFT"), eq("INVENTORY_RECONCILIATION"),
                isNull(), isNull(), contains("variance=-2"));
    }

    @Test
    void submitsOnlyDraftReconciliations() {
        InventoryReconciliation item = reconciliation(3L, 10, 7, 5, InventoryReconciliation.Status.DRAFT);
        when(reconciliations.findByIdForUpdate(3L)).thenReturn(Optional.of(item));
        when(reconciliations.save(any())).thenAnswer(call -> call.getArgument(0));

        InventoryReconciliation result = service.submit(3L, "librarian");

        assertEquals(InventoryReconciliation.Status.SUBMITTED, result.getStatus());
        assertEquals("librarian", result.getSubmittedBy());
        assertNotNull(result.getSubmittedAt());
        verify(audit).record(eq("RECONCILIATION_SUBMITTED"), eq("INVENTORY_RECONCILIATION"),
                eq(3L), any(), contains("status=SUBMITTED"));
    }

    @Test
    void administratorApprovalAppliesVarianceThroughInventoryMovementLedger() {
        Book book = book(11L, 10, 7);
        InventoryReconciliation item = reconciliation(4L, 10, 7, 5, InventoryReconciliation.Status.SUBMITTED);
        item.setBook(book);
        when(reconciliations.findByIdForUpdate(4L)).thenReturn(Optional.of(item));
        when(books.findByIdForUpdate(11L)).thenReturn(Optional.of(book));
        InventoryMovement movement = new InventoryMovement();
        movement.setId(91L);
        when(inventory.adjustStock(11L, -2, InventoryMovement.Reason.CORRECTION,
                "admin", "Reconciliation #4")).thenReturn(movement);
        when(reconciliations.save(any())).thenAnswer(call -> call.getArgument(0));

        InventoryReconciliation result = service.approve(4L, "admin");

        assertEquals(InventoryReconciliation.Status.APPROVED, result.getStatus());
        assertEquals("admin", result.getReviewedBy());
        assertSame(movement, result.getInventoryMovement());
        verify(inventory).adjustStock(11L, -2, InventoryMovement.Reason.CORRECTION,
                "admin", "Reconciliation #4");
        verify(audit).record(eq("RECONCILIATION_APPROVED"), eq("INVENTORY_RECONCILIATION"),
                eq(4L), any(), contains("movementId=91"));
    }

    @Test
    void refusesApprovalWhenCatalogueChangedAfterPhysicalCount() {
        InventoryReconciliation item = reconciliation(5L, 10, 7, 5, InventoryReconciliation.Status.SUBMITTED);
        item.setBook(book(11L, 10, 7));
        when(reconciliations.findByIdForUpdate(5L)).thenReturn(Optional.of(item));
        when(books.findByIdForUpdate(11L)).thenReturn(Optional.of(book(11L, 10, 6)));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.approve(5L, "admin"));

        assertTrue(error.getMessage().contains("stock changed"));
        verifyNoInteractions(inventory);
        verify(reconciliations, never()).save(any());
    }

    @Test
    void zeroVarianceApprovalDoesNotCreateAnUnnecessaryStockMovement() {
        Book book = book(11L, 10, 7);
        InventoryReconciliation item = reconciliation(6L, 10, 7, 7, InventoryReconciliation.Status.SUBMITTED);
        item.setBook(book);
        when(reconciliations.findByIdForUpdate(6L)).thenReturn(Optional.of(item));
        when(books.findByIdForUpdate(11L)).thenReturn(Optional.of(book));
        when(reconciliations.save(any())).thenAnswer(call -> call.getArgument(0));

        InventoryReconciliation result = service.approve(6L, "admin");

        assertEquals(InventoryReconciliation.Status.APPROVED, result.getStatus());
        assertNull(result.getInventoryMovement());
        verifyNoInteractions(inventory);
    }

    @Test
    void rejectionRequiresCommentAndDoesNotChangeStock() {
        InventoryReconciliation item = reconciliation(7L, 10, 7, 5, InventoryReconciliation.Status.SUBMITTED);
        when(reconciliations.findByIdForUpdate(7L)).thenReturn(Optional.of(item));
        when(reconciliations.save(any())).thenAnswer(call -> call.getArgument(0));

        assertThrows(IllegalArgumentException.class, () -> service.reject(7L, "admin", " "));
        InventoryReconciliation result = service.reject(7L, "admin", "Please recount the shelf.");

        assertEquals(InventoryReconciliation.Status.REJECTED, result.getStatus());
        assertEquals("Please recount the shelf.", result.getReviewComment());
        verifyNoInteractions(inventory);
    }

    @Test
    void onlyAdministratorsCanApproveOrRejectAtServiceBoundary() throws Exception {
        assertEquals("hasRole('ADMIN')",
                InventoryReconciliationService.class.getMethod("approve", Long.class, String.class)
                        .getAnnotation(PreAuthorize.class).value());
        assertEquals("hasRole('ADMIN')",
                InventoryReconciliationService.class.getMethod("reject", Long.class, String.class, String.class)
                        .getAnnotation(PreAuthorize.class).value());
    }

    private Book book(Long id, int total, int available) {
        Book book = new Book();
        book.setId(id);
        book.setTotalCopies(total);
        book.setAvailableCopies(available);
        return book;
    }

    private InventoryReconciliation reconciliation(Long id, int total, int available, int counted,
            InventoryReconciliation.Status status) {
        InventoryReconciliation item = new InventoryReconciliation();
        item.setId(id);
        item.setTotalAtCount(total);
        item.setAvailableAtCount(available);
        item.setCountedAvailable(counted);
        item.setVariance(counted - available);
        item.setStatus(status);
        item.setReason("Physical count");
        item.setCreatedBy("librarian");
        return item;
    }
}
