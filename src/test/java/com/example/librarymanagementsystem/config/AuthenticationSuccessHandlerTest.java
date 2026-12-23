package com.example.librarymanagementsystem.config;

import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AuthenticationSuccessHandlerTest {

    private final SecurityConfig securityConfig = new SecurityConfig();

    @Test
    void memberIsRedirectedToMemberDashboardWithContextPath() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("/library");
        MockHttpServletResponse response = new MockHttpServletResponse();

        securityConfig.authenticationSuccessHandler().onAuthenticationSuccess(
                request, response,
                new TestingAuthenticationToken("member", "credentials", "ROLE_MEMBER"));

        assertEquals("/library/member/dashboard", response.getRedirectedUrl());
    }

    @Test
    void administratorIsRedirectedToStaffDashboard() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        securityConfig.authenticationSuccessHandler().onAuthenticationSuccess(
                request, response,
                new TestingAuthenticationToken("admin", "credentials", "ROLE_ADMIN"));

        assertEquals("/dashboard", response.getRedirectedUrl());
    }

    @Test
    void librarianIsRedirectedToStaffDashboard() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        securityConfig.authenticationSuccessHandler().onAuthenticationSuccess(
                request, response,
                new TestingAuthenticationToken("librarian", "credentials", "ROLE_LIBRARIAN"));

        assertEquals("/dashboard", response.getRedirectedUrl());
    }
}
