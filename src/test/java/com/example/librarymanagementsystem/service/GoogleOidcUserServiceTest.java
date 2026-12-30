package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibraryUser;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoogleOidcUserServiceTest {
    @Test
    void mapsVerifiedGoogleIdentityToDigitalReaderAuthorityOnly() {
        GoogleAccountProvisioningService accounts = mock(GoogleAccountProvisioningService.class);
        @SuppressWarnings("unchecked")
        OAuth2UserService<OidcUserRequest, OidcUser> delegate = mock(OAuth2UserService.class);
        OidcUserRequest request = mock(OidcUserRequest.class);
        OidcUser googleUser = mock(OidcUser.class);
        OidcIdToken idToken = idToken(true);
        when(delegate.loadUser(request)).thenReturn(googleUser);
        when(googleUser.getClaimAsBoolean("email_verified")).thenReturn(true);
        when(googleUser.getSubject()).thenReturn("google-subject");
        when(googleUser.getEmail()).thenReturn("reader@example.com");
        when(googleUser.getIdToken()).thenReturn(idToken);
        when(accounts.provision("google-subject", "reader@example.com", true))
                .thenReturn(new LibraryUser());

        GoogleOidcUserService service = new GoogleOidcUserService(accounts, delegate);
        OidcUser principal = service.loadUser(request);

        assertEquals("google-subject", principal.getName());
        assertEquals(1, principal.getAuthorities().size());
        assertEquals("ROLE_DIGITAL_READER",
                principal.getAuthorities().iterator().next().getAuthority());
        verify(accounts).provision("google-subject", "reader@example.com", true);
    }

    @Test
    void refusesUnverifiedGoogleEmailBeforeProvisioning() {
        GoogleAccountProvisioningService accounts = mock(GoogleAccountProvisioningService.class);
        @SuppressWarnings("unchecked")
        OAuth2UserService<OidcUserRequest, OidcUser> delegate = mock(OAuth2UserService.class);
        OidcUserRequest request = mock(OidcUserRequest.class);
        OidcUser googleUser = mock(OidcUser.class);
        when(delegate.loadUser(request)).thenReturn(googleUser);
        when(googleUser.getClaimAsBoolean("email_verified")).thenReturn(false);

        GoogleOidcUserService service = new GoogleOidcUserService(accounts, delegate);
        assertThrows(OAuth2AuthenticationException.class, () -> service.loadUser(request));
        verifyNoInteractions(accounts);
    }

    private OidcIdToken idToken(boolean verified) {
        Instant issuedAt = Instant.now();
        return new OidcIdToken("test-id-token", issuedAt, issuedAt.plusSeconds(300),
                Map.of("sub", "google-subject", "email", "reader@example.com",
                        "email_verified", verified));
    }
}
