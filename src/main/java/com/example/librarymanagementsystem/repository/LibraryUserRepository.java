package com.example.librarymanagementsystem.repository;

import com.example.librarymanagementsystem.model.LibraryUser;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface LibraryUserRepository extends JpaRepository<LibraryUser, Long> {
    Optional<LibraryUser> findByUsernameIgnoreCase(String username);
    Optional<LibraryUser> findByMemberId(Long memberId);
    long countByRoleAndEnabledTrue(LibraryUser.Role role);
}