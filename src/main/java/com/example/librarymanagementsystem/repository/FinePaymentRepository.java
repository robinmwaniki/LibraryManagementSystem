package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.FinePayment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.util.List;

public interface FinePaymentRepository extends JpaRepository<FinePayment, Long> {
    List<FinePayment> findByBorrowingIdOrderByPaidAtAscIdAsc(Long borrowingId);

    @Query(value = """
        SELECT p FROM FinePayment p
        JOIN FETCH p.borrowing b
        JOIN FETCH b.book
        WHERE b.member.id = :memberId
        """,
        countQuery = """
        SELECT COUNT(p) FROM FinePayment p
        JOIN p.borrowing b
        WHERE b.member.id = :memberId
        """)
    Page<FinePayment> findMemberHistory(@Param("memberId") Long memberId, Pageable pageable);

    @Query("""
        SELECT p FROM FinePayment p
        JOIN FETCH p.borrowing b
        JOIN FETCH b.book
        JOIN FETCH b.member
        WHERE p.id = :paymentId
        """)
    java.util.Optional<FinePayment> findReceiptById(@Param("paymentId") Long paymentId);


    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM FinePayment p WHERE p.borrowing.id = :borrowingId")
    BigDecimal sumByBorrowingId(@Param("borrowingId") Long borrowingId);
    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM FinePayment p WHERE p.borrowing.member.id = :memberId")
    BigDecimal sumByMemberId(@Param("memberId") Long memberId);
}