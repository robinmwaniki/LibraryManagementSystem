package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.LibraryUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MemberRegistrationController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class MemberRegistrationControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private LibraryUserService users;

    @Test
    void anonymousVisitorCanOpenRegistrationPage() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"));
    }

    @Test
    void validRequestIsQueuedForAdministratorApproval() throws Exception {
        mockMvc.perform(post("/register")
                        .param("membershipId", "42")
                        .param("email", "member@example.com")
                        .param("username", "member42")
                        .param("password", "LongPassword#2026")
                        .param("confirmPassword", "LongPassword#2026")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register?submitted"));

        verify(users).requestMemberAccount(42L, "member@example.com", "member42", "LongPassword#2026");
    }

    @Test
    void mismatchedPasswordsAreRejectedBeforeCreatingARequest() throws Exception {
        mockMvc.perform(post("/register")
                        .param("membershipId", "42")
                        .param("email", "member@example.com")
                        .param("username", "member42")
                        .param("password", "LongPassword#2026")
                        .param("confirmPassword", "DifferentPassword#2026")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/register"));

        verifyNoInteractions(users);
    }
}
