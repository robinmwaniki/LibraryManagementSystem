package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Book;
import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.repository.BookRepository;
import com.example.librarymanagementsystem.repository.InventoryMovementRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {
    @Mock private BookRepository bookRepository;
    @Mock private InventoryMovementRepository movementRepository;
    @Mock private AuditService auditService;
    @InjectMocks private InventoryService inventoryService;

    @BeforeEach
    void injectAuditService() { inventoryService.setAuditService(auditService); }

    @Test
    void purchaseAddsTotalAndAvailableStockAndRecordsActorAndReference() {
        Book book = book(10, 7);
        when(bookRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);
        when(movementRepository.save(any(InventoryMovement.class))).thenAnswer(i -> i.getArgument(0));

        InventoryMovement movement = inventoryService.adjustStock(
                4L, 3, InventoryMovement.Reason.PURCHASE, "librarian", "PO-2026-009");

        assertEquals(13, book.getTotalCopies());
        assertEquals(10, book.getAvailableCopies());
        assertEquals(3, movement.getQuantityDelta());
        assertEquals(10, movement.getTotalBefore());
        assertEquals(13, movement.getTotalAfter());
        assertEquals(7, movement.getAvailableBefore());
        assertEquals(10, movement.getAvailableAfter());
        assertEquals("librarian", movement.getActor());
        assertEquals("PO-2026-009", movement.getReference());
        verify(bookRepository).findByIdForUpdate(4L);
        verify(auditService).record(eq("INVENTORY_ADJUSTMENT"), eq("BOOK"), eq(4L), anyString(), anyString());
    }

    @Test
    void damagedCopiesCanOnlyBeRemovedFromUnallocatedStock() {
        Book book = book(10, 7); // Three copies are already borrowed or reserved.
        when(bookRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(book));
        when(bookRepository.save(book)).thenReturn(book);
        when(movementRepository.save(any(InventoryMovement.class))).thenAnswer(i -> i.getArgument(0));

        InventoryMovement movement = inventoryService.adjustStock(
                4L, -2, InventoryMovement.Reason.DAMAGED, "librarian", null);

        assertEquals(8, book.getTotalCopies());
        assertEquals(5, book.getAvailableCopies());
        assertEquals(-2, movement.getQuantityDelta());
        assertNull(movement.getReference());
    }

    @Test
    void rejectsRemovingMoreCopiesThanAreAvailable() {
        Book book = book(10, 7);
        when(bookRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(book));

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock(
                4L, -8, InventoryMovement.Reason.LOST, "librarian", "INC-44"));

        assertEquals(10, book.getTotalCopies());
        assertEquals(7, book.getAvailableCopies());
        verify(bookRepository, never()).save(any(Book.class));
        verifyNoInteractions(movementRepository);
    }

    @Test
    void rejectsReasonAndQuantityDirectionMismatch() {
        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock(
                4L, -1, InventoryMovement.Reason.PURCHASE, "librarian", null));
        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock(
                4L, 1, InventoryMovement.Reason.DAMAGED, "librarian", null));
        verifyNoInteractions(bookRepository, movementRepository);
    }

    @Test
    void rejectsZeroQuantityAndMissingActorBeforeLockingBook() {
        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock(
                4L, 0, InventoryMovement.Reason.CORRECTION, "librarian", null));
        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock(
                4L, 1, InventoryMovement.Reason.PURCHASE, " ", null));
        verifyNoInteractions(bookRepository, movementRepository);
    }

    @Test
    void rejectsStockOverflowWithoutPersistingInventoryOrMovement() {
        Book book = book(Integer.MAX_VALUE, Integer.MAX_VALUE);
        when(bookRepository.findByIdForUpdate(4L)).thenReturn(Optional.of(book));

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock(
                4L, 1, InventoryMovement.Reason.PURCHASE, "librarian", "PO-OVERFLOW"));

        assertEquals(Integer.MAX_VALUE, book.getTotalCopies());
        assertEquals(Integer.MAX_VALUE, book.getAvailableCopies());
        verify(bookRepository, never()).save(any(Book.class));
        verifyNoInteractions(movementRepository, auditService);
    }

    @Test
    void missingBookDoesNotCreateInventoryMovementOrAuditEvent() {
        when(bookRepository.findByIdForUpdate(404L)).thenReturn(Optional.empty());

        assertThrows(com.example.librarymanagementsystem.exception.ResourceNotFoundException.class,
                () -> inventoryService.adjustStock(
                        404L, 1, InventoryMovement.Reason.PURCHASE, "librarian", null));

        verify(bookRepository).findByIdForUpdate(404L);
        verify(bookRepository, never()).save(any(Book.class));
        verifyNoInteractions(movementRepository, auditService);
    }

    private Book book(int total, int available) {
        Book book = new Book();
        book.setId(4L);
        book.setTitle("Inventory test book");
        book.setTotalCopies(total);
        book.setAvailableCopies(available);
        return book;
    }
}
