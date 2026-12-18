package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.InventoryReconciliation;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface InventoryReconciliationRepository extends JpaRepository<InventoryReconciliation, Long> {
    Page<InventoryReconciliation> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM InventoryReconciliation r WHERE r.id = :id")
    Optional<InventoryReconciliation> findByIdForUpdate(@Param("id") Long id);
}
