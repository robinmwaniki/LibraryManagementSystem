package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.DigitalTitle;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.repository.query.Param;

public interface DigitalTitleRepository extends JpaRepository<DigitalTitle, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DigitalTitle d where d.id = :id")
    Optional<DigitalTitle> findByIdForUpdate(@Param("id") Long id);
    Page<DigitalTitle> findAllByActiveTrueAndRightsReviewStatusOrderByCreatedAtAsc(
            DigitalTitle.RightsReviewStatus status, Pageable pageable);
    @Query("""
        SELECT d FROM DigitalTitle d
        WHERE d.active = true
          AND (:term IS NULL OR :term = ''
               OR LOWER(d.title) LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(d.author) LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(COALESCE(d.description, '')) LIKE LOWER(CONCAT('%', :term, '%')))
        """)
    Page<DigitalTitle> searchActive(@Param("term") String term, Pageable pageable);

    @Query("""
        SELECT d FROM DigitalTitle d
        WHERE d.active = true
          AND d.rightsReviewStatus = :reviewStatus
          AND d.rightsStatus IN (:publicDomain, :openAccess)
          AND (:term IS NULL OR :term = ''
               OR LOWER(d.title) LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(d.author) LIKE LOWER(CONCAT('%', :term, '%'))
               OR LOWER(COALESCE(d.description, '')) LIKE LOWER(CONCAT('%', :term, '%')))
        """)
    Page<DigitalTitle> searchPubliclyDiscoverable(@Param("term") String term,
            @Param("reviewStatus") DigitalTitle.RightsReviewStatus reviewStatus,
            @Param("publicDomain") DigitalTitle.RightsStatus publicDomain,
            @Param("openAccess") DigitalTitle.RightsStatus openAccess,
            Pageable pageable);
}
