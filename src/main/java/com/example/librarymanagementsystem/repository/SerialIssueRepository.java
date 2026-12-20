package com.example.librarymanagementsystem.repository;
import com.example.librarymanagementsystem.model.SerialIssue;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
public interface SerialIssueRepository extends JpaRepository<SerialIssue,Long>{
 boolean existsBySubscriptionIdAndIssueNumberIgnoreCase(Long subscriptionId,String issueNumber);
 List<SerialIssue> findBySubscriptionIdOrderByExpectedDateAscIdAsc(Long subscriptionId);
 Optional<SerialIssue> findByIdAndSubscriptionId(Long id,Long subscriptionId);
}