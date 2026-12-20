package com.example.librarymanagementsystem.repository;
import com.example.librarymanagementsystem.model.AcquisitionOrder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.Optional;
public interface AcquisitionOrderRepository extends JpaRepository<AcquisitionOrder,Long>{
 boolean existsByOrderNumberIgnoreCase(String orderNumber);
 @Lock(LockModeType.PESSIMISTIC_WRITE) @Query("select o from AcquisitionOrder o join fetch o.fund join fetch o.supplier where o.id=:id") Optional<AcquisitionOrder> findByIdForUpdate(@Param("id") Long id);
}