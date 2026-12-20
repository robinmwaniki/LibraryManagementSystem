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

    @Query("SELECT COALESCE(SUM(br.fine), 0) FROM BorrowingRecord br WHERE br.member.id = :memberId")
    Double sumAssessedFinesByMemberId(@Param("memberId") Long memberId);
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
        WHERE (CAST(:status AS string) IS NULL OR br.status = :status)
          AND (:overdueOnly = false OR (br.status = 'BORROWED' AND br.dueDate < CURRENT_TIMESTAMP))
          AND (CAST(:memberId AS long) IS NULL OR br.member.id = :memberId)
          AND (CAST(:fromDate AS timestamp) IS NULL OR br.borrowDate >= :fromDate)
          AND (CAST(:toDateExclusive AS timestamp) IS NULL OR br.borrowDate < :toDateExclusive)
        """,
        countQuery = """
        SELECT COUNT(br) FROM BorrowingRecord br
        WHERE (CAST(:status AS string) IS NULL OR br.status = :status)
          AND (:overdueOnly = false OR (br.status = 'BORROWED' AND br.dueDate < CURRENT_TIMESTAMP))
          AND (CAST(:memberId AS long) IS NULL OR br.member.id = :memberId)
          AND (CAST(:fromDate AS timestamp) IS NULL OR br.borrowDate >= :fromDate)
          AND (CAST(:toDateExclusive AS timestamp) IS NULL OR br.borrowDate < :toDateExclusive)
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
          AND (CAST(:status AS string) IS NULL OR br.status = :status)
          AND (CAST(:fromDate AS timestamp) IS NULL OR br.borrowDate >= :fromDate)
          AND (CAST(:toDateExclusive AS timestamp) IS NULL OR br.borrowDate < :toDateExclusive)
        """,
        countQuery = """
        SELECT COUNT(br) FROM BorrowingRecord br
        WHERE br.member.id = :memberId
          AND (CAST(:status AS string) IS NULL OR br.status = :status)
          AND (CAST(:fromDate AS timestamp) IS NULL OR br.borrowDate >= :fromDate)
          AND (CAST(:toDateExclusive AS timestamp) IS NULL OR br.borrowDate < :toDateExclusive)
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
    @Query(value = """
        SELECT br.* FROM borrowing_records br
        JOIN books b ON b.id = br.book_id
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.borrow_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.borrow_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
          AND (CAST(:status AS VARCHAR) IS NULL OR br.status = CAST(:status AS VARCHAR))
        ORDER BY br.borrow_date DESC, br.id DESC
        """, nativeQuery = true)
    List<BorrowingRecord> findReportBorrowings(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category,
            @Param("status") String status);


    @Query(value = """
        SELECT br.* FROM borrowing_records br
        JOIN books b ON b.id = br.book_id
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.borrow_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.borrow_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
          AND (CAST(:status AS VARCHAR) IS NULL OR br.status = CAST(:status AS VARCHAR))
        ORDER BY br.borrow_date DESC, br.id DESC
        """,
        countQuery = """
        SELECT COUNT(*) FROM borrowing_records br
        JOIN books b ON b.id = br.book_id
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.borrow_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.borrow_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
          AND (CAST(:status AS VARCHAR) IS NULL OR br.status = CAST(:status AS VARCHAR))
        """, nativeQuery = true)
    Page<BorrowingRecord> findReportBorrowingsPage(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category,
            @Param("status") String status,
            Pageable pageable);

    @Query(value = """
        SELECT b.title AS label, COUNT(br.id) AS total
        FROM borrowing_records br JOIN books b ON b.id = br.book_id
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.borrow_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.borrow_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
          AND (CAST(:status AS VARCHAR) IS NULL OR br.status = CAST(:status AS VARCHAR))
        GROUP BY b.id, b.title
        ORDER BY COUNT(br.id) DESC, b.title ASC
        """, nativeQuery = true)
    List<ReportAggregateProjection> findPopularBookAggregates(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category,
            @Param("status") String status,
            Pageable pageable);

    @Query(value = """
        SELECT CONCAT(m.first_name, ' ', m.last_name) AS label, COUNT(br.id) AS total
        FROM borrowing_records br
        JOIN members m ON m.id = br.member_id
        JOIN books b ON b.id = br.book_id
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.borrow_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.borrow_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
          AND (CAST(:status AS VARCHAR) IS NULL OR br.status = CAST(:status AS VARCHAR))
        GROUP BY m.id, m.first_name, m.last_name
        ORDER BY COUNT(br.id) DESC, m.last_name ASC, m.first_name ASC
        """, nativeQuery = true)
    List<ReportAggregateProjection> findActiveMemberAggregates(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category,
            @Param("status") String status,
            Pageable pageable);

    @Query(value = """
        SELECT TO_CHAR(br.borrow_date, 'YYYY-MM') AS label, COUNT(*) AS total
        FROM borrowing_records br JOIN books b ON b.id = br.book_id
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.borrow_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.borrow_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
          AND (CAST(:status AS VARCHAR) IS NULL OR br.status = CAST(:status AS VARCHAR))
        GROUP BY TO_CHAR(br.borrow_date, 'YYYY-MM')
        ORDER BY label
        """, nativeQuery = true)
    List<ReportAggregateProjection> findMonthlyBorrowingAggregates(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category,
            @Param("status") String status);

    @Query(value = """
        SELECT TO_CHAR(br.return_date, 'YYYY-MM') AS label, COUNT(*) AS total
        FROM borrowing_records br JOIN books b ON b.id = br.book_id
        WHERE br.return_date IS NOT NULL
          AND (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.return_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.return_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
        GROUP BY TO_CHAR(br.return_date, 'YYYY-MM')
        ORDER BY label
        """, nativeQuery = true)
    List<ReportAggregateProjection> findMonthlyReturnAggregates(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category);

    @Query(value = """
        SELECT TO_CHAR(br.due_date, 'YYYY-MM') AS label, COUNT(*) AS total
        FROM borrowing_records br JOIN books b ON b.id = br.book_id
        WHERE br.status = 'BORROWED' AND br.due_date < CURRENT_TIMESTAMP
          AND (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.due_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.due_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
        GROUP BY TO_CHAR(br.due_date, 'YYYY-MM')
        ORDER BY label
        """, nativeQuery = true)
    List<ReportAggregateProjection> findMonthlyOverdueAggregates(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category);

    @Query(value = """
        SELECT COUNT(*) FROM borrowing_records br
        JOIN books b ON b.id = br.book_id
        WHERE br.status = 'BORROWED' AND br.due_date < CURRENT_TIMESTAMP
          AND (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.due_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.due_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
        """, nativeQuery = true)
    long countReportOverdueLoans(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category);

    @Query(value = """
        SELECT COALESCE(SUM(br.fine), 0) FROM borrowing_records br
        JOIN books b ON b.id = br.book_id
        WHERE (CAST(:startInclusive AS TIMESTAMP) IS NULL OR br.borrow_date >= CAST(:startInclusive AS TIMESTAMP))
          AND (CAST(:endExclusive AS TIMESTAMP) IS NULL OR br.borrow_date < CAST(:endExclusive AS TIMESTAMP))
          AND (CAST(:category AS VARCHAR) IS NULL OR LOWER(b.category) = LOWER(CAST(:category AS VARCHAR)))
          AND (CAST(:status AS VARCHAR) IS NULL OR br.status = CAST(:status AS VARCHAR))
        """, nativeQuery = true)
    Double sumReportFines(
            @Param("startInclusive") LocalDateTime startInclusive,
            @Param("endExclusive") LocalDateTime endExclusive,
            @Param("category") String category,
            @Param("status") String status);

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
