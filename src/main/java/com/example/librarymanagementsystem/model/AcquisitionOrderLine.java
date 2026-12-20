package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.math.BigDecimal;

@Entity
@Table(name="acquisition_order_lines")
@Getter @Setter @NoArgsConstructor
public class AcquisitionOrderLine {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @JsonIgnore @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="order_id",nullable=false) private AcquisitionOrder order;
 @JsonIgnore @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="book_id",nullable=false) private Book book;
 @JsonProperty("bookId") public Long getBookId(){return book==null?null:book.getId();}
 @Column(name="ordered_quantity",nullable=false) private int orderedQuantity;
 @Column(name="received_quantity",nullable=false) private int receivedQuantity;
 @Column(name="unit_cost",nullable=false,precision=14,scale=2) private BigDecimal unitCost;
 @Transient public BigDecimal getLineTotal(){return unitCost.multiply(BigDecimal.valueOf(orderedQuantity));}
}