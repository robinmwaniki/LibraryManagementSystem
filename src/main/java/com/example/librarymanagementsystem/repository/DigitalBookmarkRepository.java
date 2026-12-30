package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.DigitalBookmark;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface DigitalBookmarkRepository extends JpaRepository<DigitalBookmark, Long> {
    List<DigitalBookmark> findAllByMemberIdAndDigitalTitleIdAndLocationCfiIsNullOrderByPageNumberAsc(Long memberId, Long titleId);
    List<DigitalBookmark> findAllByMemberIdAndDigitalTitleIdAndLocationCfiIsNotNullOrderByCreatedAtAsc(Long memberId, Long titleId);
    Optional<DigitalBookmark> findByIdAndMemberIdAndDigitalTitleId(Long id, Long memberId, Long titleId);
    List<DigitalBookmark> findAllByLibraryUserIdAndDigitalTitleIdAndLocationCfiIsNullOrderByPageNumberAsc(Long userId, Long titleId);
    List<DigitalBookmark> findAllByLibraryUserIdAndDigitalTitleIdAndLocationCfiIsNotNullOrderByCreatedAtAsc(Long userId, Long titleId);
    Optional<DigitalBookmark> findByIdAndLibraryUserIdAndDigitalTitleId(Long id, Long userId, Long titleId);
}
