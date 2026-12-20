package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name="serial_issues",uniqueConstraints=@UniqueConstraint(name="uk_serial_issue_subscription_number",columnNames={"subscription_id","issue_number"}),indexes=@Index(name="idx_serial_issues_expected_date",columnList="status,expected_date"))
@Getter @Setter @NoArgsConstructor
public class SerialIssue {
 public enum Status { EXPECTED, RECEIVED, MISSING, CLAIMED }
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @JsonIgnore @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="subscription_id",nullable=false) private SerialSubscription subscription;
 @Column(name="issue_number",nullable=false,length=80) private String issueNumber;
 @Column(name="expected_date",nullable=false) private LocalDate expectedDate;
 @Column(name="received_date") private LocalDate receivedDate;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) private Status status=Status.EXPECTED;
 @Column(name="claim_reference",length=120) private String claimReference;
 @Column(name="claim_note",length=500) private String claimNote;
 @Column(name="updated_at",nullable=false) private LocalDateTime updatedAt;
 @PrePersist @PreUpdate void onSave(){updatedAt=LocalDateTime.now();if(status==null)status=Status.EXPECTED;}
}