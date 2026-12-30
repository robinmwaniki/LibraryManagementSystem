package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibraryUserServiceInvariantTest {
    @Mock private LibraryUserRepository users;
    @Mock private MemberRepository members;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditService auditService;

    private LibraryUserService service;

    @BeforeEach
    void setUp() {
        service = new LibraryUserService(users, members, passwordEncoder, auditService);
    }

    @Test
    void rejectsPasswordsShorterThanTwelveCharactersBeforePersisting() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.create("new-librarian", "short-pass", LibraryUser.Role.LIBRARIAN));

        assertEquals("Password must contain at least 12 characters.", error.getMessage());
        verifyNoInteractions(users, passwordEncoder, auditService);
    }

    @Test
    void rejectsMemberRoleWhenCreatingAnUnlinkedStaffAccount() {
        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.create("new-member", "long-enough-password", LibraryUser.Role.MEMBER));

        assertEquals("Select a valid staff account role.", error.getMessage());
        verifyNoInteractions(users, passwordEncoder, auditService);
    }

    @Test
    void preventsDemotingTheLastEnabledAdministrator() {
        LibraryUser admin = administrator(1L, "admin");
        when(users.findEnabledByRoleForUpdate(LibraryUser.Role.ADMIN)).thenReturn(List.of(admin));
        when(users.findByIdForUpdate(1L)).thenReturn(Optional.of(admin));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.updateRole(1L, LibraryUser.Role.LIBRARIAN, "another-admin"));

        assertEquals("The last active administrator cannot be demoted.", error.getMessage());
        verify(users, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void preventsDisablingTheLastEnabledAdministrator() {
        LibraryUser admin = administrator(1L, "admin");
        when(users.findEnabledByRoleForUpdate(LibraryUser.Role.ADMIN)).thenReturn(List.of(admin));
        when(users.findByIdForUpdate(1L)).thenReturn(Optional.of(admin));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.setEnabled(1L, false, "another-admin"));

        assertEquals("The last active administrator cannot be disabled.", error.getMessage());
        verify(users, never()).save(any());
        verifyNoInteractions(auditService);
    }

    @Test
    void allowsDisablingAnAdministratorWhenAnotherEnabledAdministratorExists() {
        LibraryUser admin = administrator(1L, "admin");
        LibraryUser secondAdmin = administrator(2L, "second-admin");
        when(users.findEnabledByRoleForUpdate(LibraryUser.Role.ADMIN)).thenReturn(List.of(admin, secondAdmin));
        when(users.findByIdForUpdate(1L)).thenReturn(Optional.of(admin));
        when(users.save(admin)).thenReturn(admin);

        assertSame(admin, service.setEnabled(1L, false, "another-admin"));

        assertFalse(admin.isEnabled());
        verify(users).save(admin);
        verify(auditService).record("ACCOUNT_DISABLED", "LIBRARY_USER", 1L,
                "enabled=true", "enabled=false, actor=another-admin");
    }

    @Test
    void administratorCannotActivateDigitalReaderBeforeEmailVerification() {
        LibraryUser reader = new LibraryUser();
        reader.setId(9L);
        reader.setUsername("reader");
        reader.setRole(LibraryUser.Role.MEMBER);
        reader.setEmail("reader@example.com");
        reader.setEmailVerified(false);
        reader.setEnabled(false);
        when(users.findEnabledByRoleForUpdate(LibraryUser.Role.ADMIN)).thenReturn(List.of());
        when(users.findByIdForUpdate(9L)).thenReturn(Optional.of(reader));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.setEnabled(9L, true, "admin"));

        assertTrue(error.getMessage().contains("verify their email"));
        verify(users, never()).save(any());
    }

    private static LibraryUser administrator(Long id, String username) {
        LibraryUser user = new LibraryUser();
        user.setId(id);
        user.setUsername(username);
        user.setRole(LibraryUser.Role.ADMIN);
        user.setEnabled(true);
        return user;
    }
}
