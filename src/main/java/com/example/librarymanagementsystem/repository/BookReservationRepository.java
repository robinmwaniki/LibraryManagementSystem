package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.BookReservation;
import com.example.librarymanagementsystem.model.BookReservation.ReservationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface BookReservationRepository extends JpaRepository<BookReservation, Long> {

    boolean existsByBookIdAndMemberIdAndStatusIn(Long bookId, Long memberId, List<ReservationStatus> statuses);

    long countByStatus(ReservationStatus status);

    long countByMemberId(Long memberId);

    List<BookReservation> findByBookIdAndStatusOrderByCreatedAtAscIdAsc(Long bookId, ReservationStatus status);

    List<BookReservation> findByMemberIdOrderByCreatedAtDesc(Long memberId);

    Page<BookReservation> findByMemberIdOrderByCreatedAtDescIdDesc(Long memberId, Pageable pageable);

    List<BookReservation> findAllByOrderByCreatedAtAscIdAsc();

    Page<BookReservation> findAllByOrderByCreatedAtAscIdAsc(Pageable pageable);

    interface QueuePositionProjection {
        Long getReservationId();
        Integer getQueuePosition();
    }

    @Query(value = """
            WITH waiting_queue AS (
                SELECT id, ROW_NUMBER() OVER (
                    PARTITION BY book_id ORDER BY created_at ASC, id ASC
                ) AS queue_position
                FROM book_reservations
                WHERE status = 'WAITING'
            )
            SELECT id AS reservationId, queue_position AS queuePosition
            FROM waiting_queue
            WHERE id IN (:reservationIds)
            """, nativeQuery = true)
    List<QueuePositionProjection> findWaitingQueuePositions(
            @Param("reservationIds") List<Long> reservationIds);

    List<BookReservation> findByBookIdOrderByCreatedAtAscIdAsc(Long bookId);

    @Query("""
            SELECT COUNT(r) FROM BookReservation r
            WHERE r.book.id = :bookId AND r.status = :status
              AND (r.createdAt < :createdAt OR (r.createdAt = :createdAt AND r.id < :reservationId))
            """)
    long countWaitingReservationsAhead(@Param("bookId") Long bookId,
                                       @Param("status") ReservationStatus status,
                                       @Param("createdAt") LocalDateTime createdAt,
                                       @Param("reservationId") Long reservationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM BookReservation r WHERE r.id = :id")
    Optional<BookReservation> findByIdForUpdate(@Param("id") Long id);

    /**
     * Atomically claims a ready reservation for collection. The conditional update
     * is the final concurrency guard: only one transaction can transition READY
     * to COLLECTED, even if an earlier read or lock was stale.
     */
    @Modifying(flushAutomatically = true)
    @Query("""
            UPDATE BookReservation r
            SET r.status = :collectedStatus
            WHERE r.id = :id
              AND r.status = :readyStatus
              AND r.expiresAt > :now
            """)
    int claimReadyForCollection(@Param("id") Long id,
                                @Param("readyStatus") ReservationStatus readyStatus,
                                @Param("collectedStatus") ReservationStatus collectedStatus,
                                @Param("now") LocalDateTime now);

    @Query("SELECT r FROM BookReservation r WHERE r.status = :status AND r.expiresAt <= :now")
    List<BookReservation> findExpiredReadyReservations(@Param("status") ReservationStatus status,
                                                        @Param("now") LocalDateTime now);

    @Query("""
            SELECT r FROM BookReservation r
            WHERE r.book.id = :bookId AND r.status = :status AND r.expiresAt <= :now
            ORDER BY r.expiresAt ASC, r.id ASC
            """)
    List<BookReservation> findExpiredReadyReservationsForBook(@Param("bookId") Long bookId,
                                                               @Param("status") ReservationStatus status,
                                                               @Param("now") LocalDateTime now);
}
