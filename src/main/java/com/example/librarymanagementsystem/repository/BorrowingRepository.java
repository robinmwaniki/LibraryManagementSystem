package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.BorrowingRecord;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface BorrowingRepository extends JpaRepository<BorrowingRecord, Long> {
    List<BorrowingRecord> findByMemberId(Long memberId);
    List<BorrowingRecord> findByBookId(Long bookId);

    @Query("SELECT br.dueDate FROM BorrowingRecord br WHERE br.book.id = :bookId AND br.status = 'BORROWED' AND br.dueDate IS NOT NULL ORDER BY br.dueDate ASC")
    List<LocalDateTime> findOutstandingDueDatesForBook(@Param("bookId") Long bookId);

    @Query("SELECT br FROM BorrowingRecord br WHERE br.member.id = :memberId AND br.status = 'BORROWED'")
    List<BorrowingRecord> findActiveBorrowingsByMemberId(@Param("memberId") Long memberId);

    @Query("SELECT COUNT(br) FROM BorrowingRecord br WHERE br.member.id = :memberId AND br.status = 'BORROWED'")
    Long countActiveBorrowingsByMemberId(@Param("memberId") Long memberId);

    @Query("SELECT br FROM BorrowingRecord br WHERE br.status = 'BORROWED' AND br.dueDate < CURRENT_TIMESTAMP")
    List<BorrowingRecord> findOverdueBorrowings();

    @Query(value = """
        SELECT br FROM BorrowingRecord br
        WHERE (:status IS NULL OR br.status = :status)
          AND (:overdueOnly = false OR (br.status = 'BORROWED' AND br.dueDate < CURRENT_TIMESTAMP))
          AND (:memberId IS NULL OR br.member.id = :memberId)
          AND (:fromDate IS NULL OR br.borrowDate >= :fromDate)
          AND (:toDateExclusive IS NULL OR br.borrowDate < :toDateExclusive)
        """,
        countQuery = """
        SELECT COUNT(br) FROM BorrowingRecord br
        WHERE (:status IS NULL OR br.status = :status)
          AND (:overdueOnly = false OR (br.status = 'BORROWED' AND br.dueDate < CURRENT_TIMESTAMP))
          AND (:memberId IS NULL OR br.member.id = :memberId)
          AND (:fromDate IS NULL OR br.borrowDate >= :fromDate)
          AND (:toDateExclusive IS NULL OR br.borrowDate < :toDateExclusive)
        """)
    Page<BorrowingRecord> searchBorrowings(
            @Param("status") BorrowingRecord.BorrowStatus status,
            @Param("overdueOnly") boolean overdueOnly,
            @Param("memberId") Long memberId,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDateExclusive") LocalDateTime toDateExclusive,
            Pageable pageable);

    @Query(value = """
        SELECT br FROM BorrowingRecord br JOIN FETCH br.book
        WHERE br.member.id = :memberId
          AND (:status IS NULL OR br.status = :status)
          AND (:fromDate IS NULL OR br.borrowDate >= :fromDate)
          AND (:toDateExclusive IS NULL OR br.borrowDate < :toDateExclusive)
        """,
        countQuery = """
        SELECT COUNT(br) FROM BorrowingRecord br
        WHERE br.member.id = :memberId
          AND (:status IS NULL OR br.status = :status)
          AND (:fromDate IS NULL OR br.borrowDate >= :fromDate)
          AND (:toDateExclusive IS NULL OR br.borrowDate < :toDateExclusive)
        """)
    Page<BorrowingRecord> searchMemberHistory(
            @Param("memberId") Long memberId,
            @Param("status") BorrowingRecord.BorrowStatus status,
            @Param("fromDate") LocalDateTime fromDate,
            @Param("toDateExclusive") LocalDateTime toDateExclusive,
            Pageable pageable);

    /**
     * Report query with an exclusive upper timestamp. Callers convert an inclusive
     * end date to the start of the following day, preserving all end-date records.
     * Fetch joins keep the report and CSV export free from association N+1 queries.
     */
    @Query("""
        SELECT br FROM BorrowingRecord br
        JOIN FETCH br.book b
        JOIN FETCH br.member m
        WHERE (:startInclusive IS NULL OR br.borrowDate >= :startInclusive)
          AND (:endExclusive IS NULL OR br.borrowDate < :endExclusive)
          AND (:category IS NULL OR :category = '' OR LOWER(b.category) = LOWER(:category))
          AND (:status IS NULL OR br.status = :status)
        ORDER BY br.borrowDate DESC, br.id DESC
        """)
    List<BorrowingRecord> findReportBorrowings(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category,
            @Param("status") BorrowingRecord.BorrowStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT br FROM BorrowingRecord br WHERE br.id = :id")
    Optional<BorrowingRecord> findByIdForUpdate(@Param("id") Long id);

    long countByStatus(BorrowingRecord.BorrowStatus status);
    boolean existsByMemberId(Long memberId);
    boolean existsByBookId(Long bookId);

    @Query("SELECT COUNT(br) FROM BorrowingRecord br WHERE br.status = 'BORROWED' AND br.dueDate < CURRENT_TIMESTAMP")
    long countOverdueBorrowings();

    @Query("SELECT COALESCE(SUM(br.fine), 0) FROM BorrowingRecord br")
    Double sumRecordedFines();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        SELECT br FROM BorrowingRecord br
        WHERE br.status = 'BORROWED'
          AND br.dueDate IS NOT NULL
          AND br.dueDate <= :reminderHorizon
        ORDER BY br.dueDate ASC, br.id ASC
        """)
    List<BorrowingRecord> findActiveBorrowingsDueBy(@Param("reminderHorizon") LocalDateTime reminderHorizon);

    @Query("SELECT br FROM BorrowingRecord br WHERE br.status = 'BORROWED' AND br.dueDate < CURRENT_TIMESTAMP AND (br.lastReminderSentAt IS NULL OR br.lastReminderSentAt < :cutoff)")
    List<BorrowingRecord> findOverdueBorrowingsForReminder(@Param("cutoff") LocalDateTime cutoff);
}
