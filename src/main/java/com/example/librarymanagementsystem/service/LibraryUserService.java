package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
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
        if (role == null) throw new IllegalArgumentException("Select a valid account role.");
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

    public LibraryUser updateRole(Long id, LibraryUser.Role role, String actor) {
        LibraryUser user = users.findById(id).orElseThrow(() -> new IllegalArgumentException("Account not found."));
        if (role == null) throw new IllegalArgumentException("Select a valid account role.");
        if (user.getUsername().equalsIgnoreCase(actor) && role != LibraryUser.Role.ADMIN) {
            throw new IllegalStateException("You cannot remove administrator access from your own account.");
        }
        if (user.isEnabled() && user.getRole() == LibraryUser.Role.ADMIN && role != LibraryUser.Role.ADMIN
                && users.countByRoleAndEnabledTrue(LibraryUser.Role.ADMIN) <= 1) {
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
        LibraryUser user = users.findById(id).orElseThrow(() -> new IllegalArgumentException("Account not found."));
        if (!enabled && user.isEnabled() && user.getRole() == LibraryUser.Role.ADMIN
                && users.countByRoleAndEnabledTrue(LibraryUser.Role.ADMIN) <= 1) {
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