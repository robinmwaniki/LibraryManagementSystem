package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name="acquisition_orders",uniqueConstraints=@UniqueConstraint(name="uk_acquisition_orders_number",columnNames="order_number"))
@Getter @Setter @NoArgsConstructor
public class AcquisitionOrder {
 public enum Status { DRAFT, APPROVED, PARTIALLY_RECEIVED, RECEIVED, CANCELLED }
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(name="order_number",nullable=false,length=40) private String orderNumber;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="supplier_id",nullable=false) private AcquisitionSupplier supplier;
 @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="fund_id",nullable=false) private AcquisitionFund fund;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=24) private Status status=Status.DRAFT;
 @Column(name="created_by",nullable=false,length=120) private String createdBy;
 @Column(name="approved_by",length=120) private String approvedBy;
 @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
 @Column(name="approved_at") private LocalDateTime approvedAt;
 @OneToMany(mappedBy="order",cascade=CascadeType.ALL,orphanRemoval=true) private List<AcquisitionOrderLine> lines=new ArrayList<>();
 @Transient public BigDecimal getOrderTotal(){return lines.stream().map(AcquisitionOrderLine::getLineTotal).reduce(BigDecimal.ZERO,BigDecimal::add);}
 @PrePersist void onCreate(){if(createdAt==null)createdAt=LocalDateTime.now();if(status==null)status=Status.DRAFT;}
}