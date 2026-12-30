package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MemberSelfRegistrationServiceTest {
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
    void createsDisabledMemberAccountOnlyAfterMembershipIdAndEmailMatch() {
        Member member = activeMember();
        when(members.findByIdForUpdate(42L)).thenReturn(Optional.of(member));
        when(users.findByMemberId(42L)).thenReturn(Optional.empty());
        when(users.findByUsernameIgnoreCase("reader42")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("LongPassword#2026")).thenReturn("encoded-password");
        when(users.save(any(LibraryUser.class))).thenAnswer(invocation -> {
            LibraryUser saved = invocation.getArgument(0);
            saved.setId(7L);
            return saved;
        });

        LibraryUser result = service.requestMemberAccount(42L, " MEMBER@example.com ", " Reader42 ",
                "LongPassword#2026");

        assertEquals("reader42", result.getUsername());
        assertEquals("encoded-password", result.getPassword());
        assertEquals(LibraryUser.Role.MEMBER, result.getRole());
        assertFalse(result.isEnabled(), "Self-registered accounts must wait for administrator approval.");
        assertSame(member, result.getMember());
        verify(auditService).record("MEMBER_PORTAL_REGISTRATION_REQUESTED", "LIBRARY_USER", 7L, null,
                "memberId=42, username=reader42");
    }

    @Test
    void rejectsEmailThatDoesNotMatchTheMembershipRecord() {
        when(members.findByIdForUpdate(42L)).thenReturn(Optional.of(activeMember()));

        IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
                () -> service.requestMemberAccount(42L, "someone-else@example.com", "reader42",
                        "LongPassword#2026"));

        assertEquals("Membership details could not be verified.", error.getMessage());
        verify(users, never()).save(any());
        verifyNoInteractions(passwordEncoder, auditService);
    }

    @Test
    void rejectsInactiveMemberships() {
        Member member = activeMember();
        member.setStatus(Member.MembershipStatus.SUSPENDED);
        when(members.findByIdForUpdate(42L)).thenReturn(Optional.of(member));

        assertThrows(IllegalArgumentException.class,
                () -> service.requestMemberAccount(42L, "member@example.com", "reader42",
                        "LongPassword#2026"));

        verify(users, never()).save(any());
    }

    @Test
    void rejectsSecondPortalAccountForTheSameMember() {
        when(members.findByIdForUpdate(42L)).thenReturn(Optional.of(activeMember()));
        when(users.findByMemberId(42L)).thenReturn(Optional.of(new LibraryUser()));

        assertThrows(IllegalArgumentException.class,
                () -> service.requestMemberAccount(42L, "member@example.com", "reader42",
                        "LongPassword#2026"));

        verify(users, never()).save(any());
        verifyNoInteractions(passwordEncoder, auditService);
    }

    @Test
    void memberPortalAccountsCannotBePromotedToStaff() {
        LibraryUser memberAccount = new LibraryUser();
        memberAccount.setRole(LibraryUser.Role.MEMBER);
        memberAccount.setMember(activeMember());
        when(users.findEnabledByRoleForUpdate(LibraryUser.Role.ADMIN)).thenReturn(List.of());
        when(users.findByIdForUpdate(9L)).thenReturn(Optional.of(memberAccount));

        assertThrows(IllegalStateException.class,
                () -> service.updateRole(9L, LibraryUser.Role.ADMIN, "admin"));

        verify(users, never()).save(any());
        verifyNoInteractions(auditService);
    }

    private static Member activeMember() {
        Member member = new Member();
        member.setId(42L);
        member.setEmail("member@example.com");
        member.setStatus(Member.MembershipStatus.ACTIVE);
        return member;
    }
}
