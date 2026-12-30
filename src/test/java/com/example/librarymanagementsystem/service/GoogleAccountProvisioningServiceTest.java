package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GoogleAccountProvisioningServiceTest {
    private LibraryUserRepository users;
    private PasswordEncoder encoder;
    private AuditService audit;
    private GoogleAccountProvisioningService service;

    @BeforeEach
    void setUp() {
        users = mock(LibraryUserRepository.class);
        encoder = mock(PasswordEncoder.class);
        audit = mock(AuditService.class);
        service = new GoogleAccountProvisioningService(users, encoder, audit);
        when(encoder.encode(anyString())).thenReturn("bcrypt-generated");
        when(users.save(any(LibraryUser.class))).thenAnswer(invocation -> {
            LibraryUser user = invocation.getArgument(0);
            if (user.getId() == null) user.setId(42L);
            return user;
        });
    }

    @Test
    void createsOnlyVerifiedDigitalReaderWithGoogleSubject() {
        when(users.findByGoogleSubject("google-subject-1")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.empty());
        when(users.findByUsernameIgnoreCase(anyString())).thenReturn(Optional.empty());

        LibraryUser created = service.provision("google-subject-1", "Reader@Example.com", true);

        assertEquals(LibraryUser.Role.MEMBER, created.getRole());
        assertNull(created.getMember());
        assertTrue(created.isEnabled());
        assertTrue(created.isEmailVerified());
        assertEquals("reader@example.com", created.getEmail());
        assertEquals("google-subject-1", created.getGoogleSubject());
        assertTrue(created.getUsername().startsWith("reader."));
        verify(users).save(created);
        verify(audit).record(eq("GOOGLE_DIGITAL_READER_CREATED"), eq("LIBRARY_USER"),
                eq(42L), isNull(), contains("role=MEMBER"));
    }

    @Test
    void rejectsUnverifiedGoogleEmailBeforeLookingUpAccounts() {
        assertThrows(IllegalArgumentException.class,
                () -> service.provision("google-subject-1", "reader@example.com", false));
        verifyNoInteractions(users);
    }

    @Test
    void linksVerifiedGoogleIdentityToExistingVerifiedDigitalReader() {
        LibraryUser existing = digitalReader();
        when(users.findByGoogleSubject("google-subject-2")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.of(existing));

        LibraryUser linked = service.provision("google-subject-2", "reader@example.com", true);

        assertSame(existing, linked);
        assertEquals("google-subject-2", linked.getGoogleSubject());
        assertEquals("reader", linked.getUsername());
        verify(users).save(existing);
        verify(audit).record(eq("GOOGLE_IDENTITY_LINKED"), eq("LIBRARY_USER"),
                eq(7L), isNull(), contains("provider=google"));
    }

    @Test
    void rejectsStaffAndPhysicalMemberAccountsInsteadOfLinkingThem() {
        LibraryUser staff = new LibraryUser();
        staff.setRole(LibraryUser.Role.ADMIN);
        staff.setEmail("reader@example.com");
        staff.setEmailVerified(true);
        staff.setEnabled(true);
        when(users.findByGoogleSubject("google-subject-3")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.of(staff));

        assertThrows(IllegalArgumentException.class,
                () -> service.provision("google-subject-3", "reader@example.com", true));
        verify(users, never()).save(any());
    }

    @Test
    void rejectsPhysicalMemberAccountEvenWhenEmailIsVerified() {
        LibraryUser physicalMember = new LibraryUser();
        physicalMember.setRole(LibraryUser.Role.MEMBER);
        physicalMember.setEmail("reader@example.com");
        physicalMember.setEmailVerified(true);
        physicalMember.setEnabled(true);
        physicalMember.setMember(new Member());
        when(users.findByGoogleSubject("google-subject-physical")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.of(physicalMember));

        assertThrows(IllegalArgumentException.class,
                () -> service.provision("google-subject-physical", "reader@example.com", true));
        verify(users, never()).save(any());
    }

    @Test
    void rejectsDisabledOrUnverifiedExistingDigitalReader() {
        LibraryUser pendingReader = digitalReader();
        pendingReader.setEnabled(false);
        when(users.findByGoogleSubject("google-subject-pending")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.of(pendingReader));

        assertThrows(IllegalArgumentException.class,
                () -> service.provision("google-subject-pending", "reader@example.com", true));
        verify(users, never()).save(any());
    }

    @Test
    void rejectsAnIdentityAlreadyLinkedToAnotherGoogleSubject() {
        LibraryUser existing = digitalReader();
        existing.setGoogleSubject("different-subject");
        when(users.findByGoogleSubject("google-subject-4")).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("reader@example.com")).thenReturn(Optional.of(existing));

        assertThrows(IllegalArgumentException.class,
                () -> service.provision("google-subject-4", "reader@example.com", true));
        verify(users, never()).save(any());
    }

    @Test
    void rejectsChangedEmailForPreviouslyLinkedGoogleSubject() {
        LibraryUser existing = digitalReader();
        existing.setGoogleSubject("google-subject-5");
        when(users.findByGoogleSubject("google-subject-5")).thenReturn(Optional.of(existing));

        assertThrows(IllegalArgumentException.class,
                () -> service.provision("google-subject-5", "other@example.com", true));
        verify(users, never()).save(any());
    }

    private LibraryUser digitalReader() {
        LibraryUser reader = new LibraryUser();
        reader.setId(7L);
        reader.setUsername("reader");
        reader.setEmail("reader@example.com");
        reader.setEmailVerified(true);
        reader.setEnabled(true);
        reader.setRole(LibraryUser.Role.MEMBER);
        reader.setMember(null);
        reader.setPassword("existing-password-hash");
        return reader;
    }
}
