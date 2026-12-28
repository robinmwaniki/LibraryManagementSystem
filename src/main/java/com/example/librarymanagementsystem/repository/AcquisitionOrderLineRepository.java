package com.example.librarymanagementsystem.repository;
import com.example.librarymanagementsystem.model.AcquisitionOrderLine;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface AcquisitionOrderLineRepository extends JpaRepository<AcquisitionOrderLine,Long>{Optional<AcquisitionOrderLine> findByIdAndOrderId(Long id,Long orderId);}