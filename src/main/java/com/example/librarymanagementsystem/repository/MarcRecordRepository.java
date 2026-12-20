package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.MarcRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Collection;

public interface MarcRecordRepository extends JpaRepository<MarcRecord, Long> {
    boolean existsByRecordControlNumber(String recordControlNumber);
    List<MarcRecord> findByRecordControlNumberIn(Collection<String> controlNumbers);
    List<MarcRecord> findAllByOrderByRecordControlNumberAsc();
}