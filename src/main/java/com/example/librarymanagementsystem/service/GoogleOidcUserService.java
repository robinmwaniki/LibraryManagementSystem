package com.example.librarymanagementsystem.service;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.util.Set;

/** Converts a verified Google OIDC identity into a reader-only application principal. */
public class GoogleOidcUserService implements OAuth2UserService<OidcUserRequest, OidcUser> {
    private final GoogleAccountProvisioningService accounts;
    private final OAuth2UserService<OidcUserRequest, OidcUser> delegate;

    public GoogleOidcUserService(GoogleAccountProvisioningService accounts) {
        this(accounts, new OidcUserService());
    }

    GoogleOidcUserService(GoogleAccountProvisioningService accounts,
            OAuth2UserService<OidcUserRequest, OidcUser> delegate) {
        this.accounts = accounts;
        this.delegate = delegate;
    }

    @Override
    public OidcUser loadUser(OidcUserRequest request) throws OAuth2AuthenticationException {
        OidcUser googleUser = delegate.loadUser(request);
        Boolean verified = googleUser.getClaimAsBoolean("email_verified");
        if (!Boolean.TRUE.equals(verified)) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_user_info"),
                    "Google must provide a verified email address.");
        }
        try {
            accounts.provision(googleUser.getSubject(), googleUser.getEmail(), true);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new OAuth2AuthenticationException(new OAuth2Error("invalid_user_info"),
                    "Google sign-in could not be completed for this account.");
        }
        return new DefaultOidcUser(
                Set.of(new SimpleGrantedAuthority("ROLE_DIGITAL_READER")),
                googleUser.getIdToken());
    }
}
