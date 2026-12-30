package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.DigitalLoan;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DigitalLoanRepository extends JpaRepository<DigitalLoan, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select l from DigitalLoan l where l.id = :id")
    Optional<DigitalLoan> findByIdForUpdate(@Param("id") Long id);

    @Query("""
        select count(l) from DigitalLoan l
        where l.digitalTitle.id = :titleId
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        """)
    long countActiveForTitle(@Param("titleId") Long titleId, @Param("now") LocalDateTime now);

    @Query("""
        select count(l) from DigitalLoan l
        where l.digitalTitle.id = :titleId
          and l.libraryUser.id = :userId
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        """)
    long countActiveForUserAndTitle(@Param("titleId") Long titleId,
                                    @Param("userId") Long userId,
                                    @Param("now") LocalDateTime now);

    @Query("""
        select l from DigitalLoan l
        where l.digitalTitle.id = :titleId
          and l.libraryUser.id = :userId
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        """)
    Optional<DigitalLoan> findActiveForUserAndTitle(@Param("titleId") Long titleId,
                                                     @Param("userId") Long userId,
                                                     @Param("now") LocalDateTime now);

    @Query("""
        select count(l) from DigitalLoan l
        where l.digitalTitle.id = :titleId
          and l.member.id = :memberId
          and l.libraryUser is null
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        """)
    long countLegacyActiveForMemberAndTitle(@Param("titleId") Long titleId,
                                            @Param("memberId") Long memberId,
                                            @Param("now") LocalDateTime now);

    @Query("""
        select l from DigitalLoan l
        where l.digitalTitle.id = :titleId
          and l.member.id = :memberId
          and l.libraryUser is null
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        """)
    Optional<DigitalLoan> findLegacyActiveForMemberAndTitle(@Param("titleId") Long titleId,
                                                             @Param("memberId") Long memberId,
                                                             @Param("now") LocalDateTime now);

    @Query("""
        select count(l) from DigitalLoan l
        where l.digitalTitle.id = :titleId
          and l.member.id = :memberId
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        """)
    long countActiveForMemberAndTitle(@Param("titleId") Long titleId,
                                      @Param("memberId") Long memberId,
                                      @Param("now") LocalDateTime now);

    @Query("""
        select l from DigitalLoan l
        where l.digitalTitle.id = :titleId
          and l.member.id = :memberId
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        """)
    Optional<DigitalLoan> findActiveForMemberAndTitle(@Param("titleId") Long titleId,
                                                       @Param("memberId") Long memberId,
                                                       @Param("now") LocalDateTime now);

    @EntityGraph(attributePaths = {"digitalTitle", "libraryUser", "member"})
    @Query("""
        select l from DigitalLoan l
        where l.libraryUser.id = :userId
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        order by l.dueAt asc
        """)
    List<DigitalLoan> findActiveForUser(@Param("userId") Long userId,
                                        @Param("now") LocalDateTime now);

    @EntityGraph(attributePaths = "digitalTitle")
    @Query("""
        select l from DigitalLoan l
        where l.member.id = :memberId
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        order by l.dueAt asc
        """)
    List<DigitalLoan> findActiveForMember(@Param("memberId") Long memberId,
                                          @Param("now") LocalDateTime now);

    @EntityGraph(attributePaths = "digitalTitle")
    @Query("""
        select l from DigitalLoan l
        where l.member.id = :memberId
          and l.libraryUser is null
          and l.status = com.example.librarymanagementsystem.model.DigitalLoan.Status.ACTIVE
          and l.dueAt > :now
        order by l.dueAt asc
        """)
    List<DigitalLoan> findLegacyActiveForMember(@Param("memberId") Long memberId,
                                                 @Param("now") LocalDateTime now);
}
