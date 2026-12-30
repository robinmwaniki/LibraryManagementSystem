package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.repository.LibraryUserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;

/** Links verified Google identities only to digital-reader accounts. */
@Service
@RequiredArgsConstructor
@Transactional
public class GoogleAccountProvisioningService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private final LibraryUserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public LibraryUser provision(String subject, String email, boolean emailVerified) {
        if (!StringUtils.hasText(subject) || subject.length() > 255
                || !StringUtils.hasText(email) || email.length() > 254 || !emailVerified) {
            throw new IllegalArgumentException("Google must provide a verified email address.");
        }
        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        LibraryUser account = users.findByGoogleSubject(subject).orElseGet(() ->
                users.findByEmailIgnoreCase(normalizedEmail).orElse(null));

        if (account != null) {
            if (account.getRole() != LibraryUser.Role.MEMBER || account.getMember() != null
                    || !account.isEnabled() || !account.isEmailVerified()
                    || !normalizedEmail.equalsIgnoreCase(account.getEmail())) {
                throw new IllegalArgumentException("This email belongs to an account that cannot be linked to Google sign-in.");
            }
            if (StringUtils.hasText(account.getGoogleSubject())
                    && !subject.equals(account.getGoogleSubject())) {
                throw new IllegalArgumentException("This reader account is already linked to another Google identity.");
            }
            if (!StringUtils.hasText(account.getGoogleSubject())) {
                account.setGoogleSubject(subject);
                account = users.save(account);
                audit.record("GOOGLE_IDENTITY_LINKED", "LIBRARY_USER", account.getId(), null,
                        "provider=google, emailVerified=true");
            }
            return account;
        }

        String username = uniqueUsername(normalizedEmail);
        byte[] randomPassword = new byte[48];
        RANDOM.nextBytes(randomPassword);
        String generatedPassword = Base64.getUrlEncoder().withoutPadding().encodeToString(randomPassword);

        LibraryUser reader = new LibraryUser();
        reader.setUsername(username);
        reader.setPassword(passwordEncoder.encode(generatedPassword));
        reader.setEmail(normalizedEmail);
        reader.setEmailVerified(true);
        reader.setGoogleSubject(subject);
        reader.setRole(LibraryUser.Role.MEMBER);
        reader.setMember(null);
        reader.setEnabled(true);
        LibraryUser saved = users.save(reader);
        audit.record("GOOGLE_DIGITAL_READER_CREATED", "LIBRARY_USER", saved.getId(), null,
                "provider=google, emailVerified=true, role=MEMBER");
        return saved;
    }

    private String uniqueUsername(String email) {
        String local = email.substring(0, email.indexOf('@')).toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9._-]", "");
        if (local.isBlank()) local = "reader";
        local = local.substring(0, Math.min(local.length(), 60));
        for (int attempt = 0; attempt < 10; attempt++) {
            String candidate = local + "." + UUID.randomUUID().toString().substring(0, 8);
            if (users.findByUsernameIgnoreCase(candidate).isEmpty()) return candidate;
        }
        throw new IllegalStateException("Unable to allocate a reader username. Please try again.");
    }
}
