package com.example.librarymanagementsystem.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity
@Table(name="acquisition_suppliers", uniqueConstraints=@UniqueConstraint(name="uk_acquisition_suppliers_name", columnNames="name"))
@Getter @Setter @NoArgsConstructor
public class AcquisitionSupplier {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
 @Column(nullable=false,length=180) private String name;
 @Column(length=180) private String contactName;
 @Column(length=180) private String email;
 @Column(length=40) private String phone;
 @Column(length=500) private String address;
 @Column(nullable=false) private boolean active=true;
 @Column(name="created_at",nullable=false) private LocalDateTime createdAt;
 @PrePersist void onCreate(){if(createdAt==null)createdAt=LocalDateTime.now();}
}