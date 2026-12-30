package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.DigitalReadingProgress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface DigitalReadingProgressRepository extends JpaRepository<DigitalReadingProgress, Long> {
    Optional<DigitalReadingProgress> findByMemberIdAndDigitalTitleId(Long memberId, Long digitalTitleId);
    Optional<DigitalReadingProgress> findByLibraryUserIdAndDigitalTitleId(Long userId, Long digitalTitleId);
}
