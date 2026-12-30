package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.LibraryUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

public interface LibraryUserRepository extends JpaRepository<LibraryUser, Long> {
    Optional<LibraryUser> findByUsernameIgnoreCase(String username);
    Optional<LibraryUser> findByEmailIgnoreCase(String email);
    Optional<LibraryUser> findByGoogleSubject(String googleSubject);
    Optional<LibraryUser> findByMemberId(Long memberId);
    long countByRoleAndEnabledTrue(LibraryUser.Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from LibraryUser u where u.role = :role and u.enabled = true order by u.id")
    List<LibraryUser> findEnabledByRoleForUpdate(@Param("role") LibraryUser.Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from LibraryUser u where u.id = :id")
    Optional<LibraryUser> findByIdForUpdate(@Param("id") Long id);
}