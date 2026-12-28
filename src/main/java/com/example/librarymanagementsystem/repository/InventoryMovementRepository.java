package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.InventoryMovement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InventoryMovementRepository extends JpaRepository<InventoryMovement, Long> {
    Page<InventoryMovement> findByBookIdOrderByOccurredAtDescIdDesc(Long bookId, Pageable pageable);
}
