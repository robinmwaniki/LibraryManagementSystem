package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name="serial_subscriptions",uniqueConstraints=@UniqueConstraint(name="uk_serial_subscriptions_issn_title",columnNames={"issn","title"}))
@Getter @Setter @NoArgsConstructor
public class SerialSubscription {
 public enum Frequency { WEEKLY, BIWEEKLY, MONTHLY, BIMONTHLY, QUARTERLY, SEMIANNUAL, ANNUAL, IRREGULAR }
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(nullable=false,length=200) private String title;
 @Column(length=20) private String issn;
 @Column(length=180) private String publisher;
 @Column(name="subscription_reference",length=100) private String subscriptionReference;
 @Column(name="start_date",nullable=false) private LocalDate startDate;
 @Column(name="end_date") private LocalDate endDate;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=20) private Frequency frequency;
 @Column(nullable=false) private boolean active=true;
 @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
 @PrePersist void onCreate(){if(createdAt==null)createdAt=LocalDateTime.now();}
}