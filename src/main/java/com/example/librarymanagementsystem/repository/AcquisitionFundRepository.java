package com.example.librarymanagementsystem.repository;
import com.example.librarymanagementsystem.model.AcquisitionFund;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
public interface AcquisitionFundRepository extends JpaRepository<AcquisitionFund,Long>{
 boolean existsByCodeIgnoreCase(String code);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select f from AcquisitionFund f where f.id=:id") Optional<AcquisitionFund> findByIdForUpdate(@Param("id") Long id);
}