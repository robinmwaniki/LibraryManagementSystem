package com.example.librarymanagementsystem.repository;
import com.example.librarymanagementsystem.model.AcquisitionSupplier;
import org.springframework.data.jpa.repository.JpaRepository;
public interface AcquisitionSupplierRepository extends JpaRepository<AcquisitionSupplier,Long>{boolean existsByNameIgnoreCase(String name);}