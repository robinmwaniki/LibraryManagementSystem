package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibraryUserServiceDigitalReaderEligibilityTest {
    @Mock private LibraryUserRepository users;
    @Mock private MemberRepository members;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private AuditService auditService;
    @InjectMocks private LibraryUserService service;

    @Test
    void acceptsEnabledVerifiedDigitalOnlyReaderWithoutPhysicalMember() {
        LibraryUser reader = digitalReader(true);
        when(users.findByUsernameIgnoreCase("reader")).thenReturn(Optional.of(reader));

        LibraryUser resolved = service.requireDigitalReaderAccountForUsername("reader");

        assertSame(reader, resolved);
        assertNull(resolved.getMember());
    }

    @Test
    void rejectsUnverifiedDigitalOnlyReader() {
        LibraryUser reader = digitalReader(false);
        when(users.findByUsernameIgnoreCase("reader")).thenReturn(Optional.of(reader));

        assertThrows(IllegalStateException.class,
                () -> service.requireDigitalReaderAccountForUsername("reader"));
    }

    @Test
    void rejectsDisabledDigitalOnlyReader() {
        LibraryUser reader = digitalReader(true);
        reader.setEnabled(false);
        when(users.findByUsernameIgnoreCase("reader")).thenReturn(Optional.of(reader));

        assertThrows(IllegalStateException.class,
                () -> service.requireDigitalReaderAccountForUsername("reader"));
    }

    @Test
    void rejectsStaffAccountFromDigitalReaderEntitlements() {
        LibraryUser staff = digitalReader(true);
        staff.setRole(LibraryUser.Role.LIBRARIAN);
        when(users.findByUsernameIgnoreCase("reader")).thenReturn(Optional.of(staff));

        assertThrows(IllegalStateException.class,
                () -> service.requireDigitalReaderAccountForUsername("reader"));
    }

    @Test
    void keepsExistingPhysicalMemberEligibilityTiedToActiveMembership() {
        LibraryUser reader = digitalReader(false);
        Member member = new Member();
        member.setStatus(Member.MembershipStatus.ACTIVE);
        reader.setMember(member);
        when(users.findByUsernameIgnoreCase("reader")).thenReturn(Optional.of(reader));

        assertSame(reader, service.requireDigitalReaderAccountForUsername("reader"));

        member.setStatus(Member.MembershipStatus.SUSPENDED);
        assertThrows(IllegalStateException.class,
                () -> service.requireDigitalReaderAccountForUsername("reader"));
    }

    private LibraryUser digitalReader(boolean verified) {
        LibraryUser reader = new LibraryUser();
        reader.setUsername("reader");
        reader.setRole(LibraryUser.Role.MEMBER);
        reader.setEnabled(true);
        reader.setEmail("reader@example.test");
        reader.setEmailVerified(verified);
        return reader;
    }
}
