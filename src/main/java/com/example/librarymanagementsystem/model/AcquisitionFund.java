package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name="acquisition_funds", uniqueConstraints=@UniqueConstraint(name="uk_acquisition_funds_code",columnNames="code"))
@Getter @Setter @NoArgsConstructor
public class AcquisitionFund {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(nullable=false,length=30) private String code;
 @Column(nullable=false,length=160) private String name;
 @Column(name="allocated_amount",nullable=false,precision=14,scale=2) private BigDecimal allocatedAmount;
 @Column(name="committed_amount",nullable=false,precision=14,scale=2) private BigDecimal committedAmount=BigDecimal.ZERO;
 @Column(name="spent_amount",nullable=false,precision=14,scale=2) private BigDecimal spentAmount=BigDecimal.ZERO;
 @Column(nullable=false,length=3) private String currency="KES";
 @Column(nullable=false) private boolean active=true;
 @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
 @PrePersist void onCreate(){if(createdAt==null)createdAt=LocalDateTime.now();if(committedAmount==null)committedAmount=BigDecimal.ZERO;if(spentAmount==null)spentAmount=BigDecimal.ZERO;}
}