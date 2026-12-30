package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import com.example.librarymanagementsystem.repository.MemberRepository;
import com.example.librarymanagementsystem.model.Member;
import org.springframework.security.access.prepost.PreAuthorize;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.util.Assert;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.util.List;
import java.util.Locale;

@Service @RequiredArgsConstructor
@Transactional
public class LibraryUserService implements CommandLineRunner {
    private final LibraryUserRepository users;
    private final MemberRepository members;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    @Value("${library.security.admin.username:admin}") private String bootstrapUsername;
    @Value("${library.security.admin.password:}") private String bootstrapPassword;

    /** Provision the first administrator once; never overwrite an existing staff account. */
    @Override
    public void run(String... args) {
        if (users.count() != 0) return;
        Assert.hasText(bootstrapUsername, "Set LIBRARY_ADMIN_USERNAME to provision the first administrator.");
        Assert.hasText(bootstrapPassword, "Set LIBRARY_ADMIN_PASSWORD to provision the first administrator.");
        create(bootstrapUsername, bootstrapPassword, LibraryUser.Role.ADMIN);
    }

    @Transactional(readOnly = true)
    public List<LibraryUser> findAll() { return users.findAll().stream()
            .sorted(java.util.Comparator.comparing(LibraryUser::getUsername, String.CASE_INSENSITIVE_ORDER)).toList(); }

    public LibraryUser create(String username, String rawPassword, LibraryUser.Role role) {
        String normalized = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(normalized) || normalized.length() > 80
                || !normalized.matches("[a-z0-9._-]+")) {
            throw new IllegalArgumentException("Username must be 1–80 characters using letters, numbers, dots, underscores or hyphens.");
        }
        if (rawPassword == null || rawPassword.length() < 12) {
            throw new IllegalArgumentException("Password must contain at least 12 characters.");
        }
        if (role == null || role == LibraryUser.Role.MEMBER) throw new IllegalArgumentException("Select a valid staff account role.");
        if (users.findByUsernameIgnoreCase(normalized).isPresent()) {
            throw new IllegalArgumentException("That username is already in use.");
        }
        LibraryUser user = new LibraryUser();
        user.setUsername(normalized);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        user.setEnabled(true);
        LibraryUser saved = users.save(user);
        auditService.record("CREATE", "LIBRARY_USER", saved.getId(), null,
                "username=" + normalized + ", role=" + role);
        return saved;
    }

    @PreAuthorize("hasRole('ADMIN')")
    public LibraryUser createMemberAccount(Long memberId, String username, String rawPassword, String actor) {
        Member member = members.findByIdForUpdate(memberId)
                .orElseThrow(() -> new IllegalArgumentException("Member not found."));
        if (member.getStatus() != Member.MembershipStatus.ACTIVE) {
            throw new IllegalStateException("Only active members can receive portal accounts.");
        }
        if (users.findByMemberId(memberId).isPresent()) {
            throw new IllegalStateException("This member already has a portal account.");
        }
        String normalized = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(normalized) || normalized.length() > 80 || !normalized.matches("[a-z0-9._-]+")) {
            throw new IllegalArgumentException("Username must use letters, numbers, dots, underscores or hyphens (maximum 80 characters).");
        }
        if (rawPassword == null || rawPassword.length() < 12) {
            throw new IllegalArgumentException("Temporary password must contain at least 12 characters.");
        }
        if (users.findByUsernameIgnoreCase(normalized).isPresent()) {
            throw new IllegalArgumentException("That username is already in use.");
        }
        LibraryUser account = new LibraryUser();
        account.setUsername(normalized);
        account.setPassword(passwordEncoder.encode(rawPassword));
        account.setRole(LibraryUser.Role.MEMBER);
        account.setMember(member);
        account.setEnabled(true);
        LibraryUser saved = users.save(account);
        auditService.record("MEMBER_PORTAL_ACCOUNT_CREATED", "LIBRARY_USER", saved.getId(), null,
                "memberId=" + memberId + ", username=" + normalized + ", actor=" + actor);
        return saved;
    }

    /** Public self-service registration: verify an existing membership and queue the portal account for admin approval. */
    public LibraryUser requestMemberAccount(Long memberId, String email, String username, String rawPassword) {
        if (memberId == null || memberId <= 0) {
            throw new IllegalArgumentException("Membership details could not be verified.");
        }
        Member member = members.findByIdForUpdate(memberId)
                .orElseThrow(() -> new IllegalArgumentException("Membership details could not be verified."));
        if (!StringUtils.hasText(email) || !member.getEmail().equalsIgnoreCase(email.trim())
                || member.getStatus() != Member.MembershipStatus.ACTIVE) {
            throw new IllegalArgumentException("Membership details could not be verified.");
        }
        if (users.findByMemberId(memberId).isPresent()) {
            throw new IllegalArgumentException("A portal account already exists or is awaiting approval for this membership.");
        }
        String normalized = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        if (!StringUtils.hasText(normalized) || normalized.length() > 80 || !normalized.matches("[a-z0-9._-]+")) {
            throw new IllegalArgumentException("Username must use letters, numbers, dots, underscores or hyphens (maximum 80 characters).");
        }
        if (rawPassword == null || rawPassword.length() < 12 || rawPassword.length() > 100) {
            throw new IllegalArgumentException("Password must contain 12 to 100 characters.");
        }
        if (users.findByUsernameIgnoreCase(normalized).isPresent()) {
            throw new IllegalArgumentException("That username is already in use.");
        }
        LibraryUser account = new LibraryUser();
        account.setUsername(normalized);
        account.setPassword(passwordEncoder.encode(rawPassword));
        account.setRole(LibraryUser.Role.MEMBER);
        account.setMember(member);
        account.setEnabled(false);
        LibraryUser saved = users.save(account);
        auditService.record("MEMBER_PORTAL_REGISTRATION_REQUESTED", "LIBRARY_USER", saved.getId(), null,
                "memberId=" + memberId + ", username=" + normalized);
        return saved;
    }


    /**
     * Resolve an enabled digital-reader account without manufacturing a physical Member.
     * Existing physical-member portal accounts remain eligible only while their membership is active.
     */
    @Transactional(readOnly = true)
    public LibraryUser requireDigitalReaderAccountForUsername(String username) {
        LibraryUser account = users.findByUsernameIgnoreCase(username)
                .filter(LibraryUser::isEnabled)
                .filter(user -> user.getRole() == LibraryUser.Role.MEMBER)
                .orElseThrow(() -> new IllegalStateException("Digital reader account is unavailable."));
        if (account.getMember() != null) {
            if (account.getMember().getStatus() != Member.MembershipStatus.ACTIVE) {
                throw new IllegalStateException("Membership is not active.");
            }
            return account;
        }
        if (!StringUtils.hasText(account.getEmail()) || !account.isEmailVerified()) {
            throw new IllegalStateException("Digital reader email verification is required.");
        }
        return account;
    }

    @Transactional(readOnly = true)
    public Member requireActiveMemberForUsername(String username) {
        LibraryUser account = users.findByUsernameIgnoreCase(username)
                .filter(LibraryUser::isEnabled)
                .filter(user -> user.getRole() == LibraryUser.Role.MEMBER && user.getMember() != null)
                .orElseThrow(() -> new IllegalStateException("Member portal account is unavailable."));
        if (account.getMember().getStatus() != Member.MembershipStatus.ACTIVE) {
            throw new IllegalStateException("Membership is not active.");
        }
        return account.getMember();
    }

    public void changeMemberPassword(String username, String currentPassword, String newPassword) {
        LibraryUser account = users.findByUsernameIgnoreCase(username)
                .filter(LibraryUser::isEnabled)
                .filter(user -> user.getRole() == LibraryUser.Role.MEMBER)
                .orElseThrow(() -> new IllegalStateException("Member portal account is unavailable."));
        if (!passwordEncoder.matches(currentPassword == null ? "" : currentPassword, account.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }
        if (newPassword == null || newPassword.length() < 12 || newPassword.length() > 100) {
            throw new IllegalArgumentException("New password must contain 12 to 100 characters.");
        }
        account.setPassword(passwordEncoder.encode(newPassword));
        users.save(account);
        auditService.record("MEMBER_PORTAL_PASSWORD_CHANGED", "LIBRARY_USER", account.getId(), null,
                "username=" + account.getUsername());
    }

    public LibraryUser updateRole(Long id, LibraryUser.Role role, String actor) {
        if (role == null || role == LibraryUser.Role.MEMBER) throw new IllegalArgumentException("Member roles are assigned only through linked portal-account provisioning.");
        List<LibraryUser> activeAdmins = users.findEnabledByRoleForUpdate(LibraryUser.Role.ADMIN);
        LibraryUser user = users.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("Account not found."));
        if (user.getMember() != null || user.getRole() == LibraryUser.Role.MEMBER) {
            throw new IllegalStateException("Member portal accounts cannot be converted into staff accounts.");
        }
        if (user.getUsername().equalsIgnoreCase(actor) && role != LibraryUser.Role.ADMIN) {
            throw new IllegalStateException("You cannot remove administrator access from your own account.");
        }
        if (user.isEnabled() && user.getRole() == LibraryUser.Role.ADMIN && role != LibraryUser.Role.ADMIN
                && activeAdmins.size() <= 1) {
            throw new IllegalStateException("The last active administrator cannot be demoted.");
        }
        LibraryUser.Role before = user.getRole();
        user.setRole(role);
        LibraryUser saved = users.save(user);
        auditService.record("ROLE_CHANGE", "LIBRARY_USER", id,
                "role=" + before, "role=" + role + ", actor=" + actor);
        return saved;
    }

    public LibraryUser setEnabled(Long id, boolean enabled, String actor) {
        List<LibraryUser> activeAdmins = users.findEnabledByRoleForUpdate(LibraryUser.Role.ADMIN);
        LibraryUser user = users.findByIdForUpdate(id).orElseThrow(() -> new IllegalArgumentException("Account not found."));
        if (enabled && user.getMember() != null
                && user.getMember().getStatus() != Member.MembershipStatus.ACTIVE) {
            throw new IllegalStateException("Only active library members can have portal access enabled.");
        }
        if (enabled && user.getRole() == LibraryUser.Role.MEMBER
                && user.getMember() == null && !user.isEmailVerified()) {
            throw new IllegalStateException("Digital readers must verify their email before account activation.");
        }
        if (!enabled && user.isEnabled() && user.getRole() == LibraryUser.Role.ADMIN
                && activeAdmins.size() <= 1) {
            throw new IllegalStateException("The last active administrator cannot be disabled.");
        }
        if (user.isEnabled() != enabled) {
            user.setEnabled(enabled);
            users.save(user);
            auditService.record(enabled ? "ACCOUNT_ENABLED" : "ACCOUNT_DISABLED", "LIBRARY_USER", id,
                    "enabled=" + !enabled, "enabled=" + enabled + ", actor=" + actor);
        }
        return user;
    }
}