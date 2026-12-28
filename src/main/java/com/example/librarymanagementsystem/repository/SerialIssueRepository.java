package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.SerialIssue;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface SerialIssueRepository extends JpaRepository<SerialIssue, Long> {
    boolean existsBySubscriptionIdAndIssueNumberIgnoreCase(Long subscriptionId, String issueNumber);

    List<SerialIssue> findBySubscriptionIdOrderByExpectedDateAscIdAsc(Long subscriptionId);

    Optional<SerialIssue> findByIdAndSubscriptionId(Long id, Long subscriptionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select issue from SerialIssue issue where issue.id = :issueId and issue.subscription.id = :subscriptionId")
    Optional<SerialIssue> findByIdAndSubscriptionIdForUpdate(
            @Param("issueId") Long issueId, @Param("subscriptionId") Long subscriptionId);
}
