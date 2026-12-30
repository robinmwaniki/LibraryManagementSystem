package com.example.librarymanagementsystem.repository;
import com.example.librarymanagementsystem.model.DigitalReaderEmailToken;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
public interface DigitalReaderEmailTokenRepository extends JpaRepository<DigitalReaderEmailToken,Long>{
 Optional<DigitalReaderEmailToken> findByTokenHash(String tokenHash);
 void deleteByUser_Id(Long userId);
}