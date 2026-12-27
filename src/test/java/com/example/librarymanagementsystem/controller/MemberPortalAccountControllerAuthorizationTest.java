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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MemberPortalAccountController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class MemberPortalAccountControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private LibraryUserService users;

    @Test
    void onlyAdministratorsCanCreateMemberPortalAccounts() throws Exception {
        mockMvc.perform(post("/members/42/portal-account")
                        .param("username", "member42")
                        .param("temporaryPassword", "TempPassword#2026")
                        .with(user("member").roles("MEMBER")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/members/42/portal-account")
                        .param("username", "member42")
                        .param("temporaryPassword", "TempPassword#2026")
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/members/42/portal-account")
                        .param("username", "member42")
                        .param("temporaryPassword", "TempPassword#2026")
                        .with(user("hr").roles("HR")).with(csrf()))
                .andExpect(status().isForbidden());

        verify(users, never()).createMemberAccount(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void anonymousVisitorCannotCreateMemberPortalAccounts() throws Exception {
        mockMvc.perform(post("/members/42/portal-account")
                        .param("username", "member42")
                        .param("temporaryPassword", "TempPassword#2026")
                        .with(csrf()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(users);
    }

    @Test
    void administratorCanCreateMemberPortalAccountForSelectedMember() throws Exception {
        mockMvc.perform(post("/members/42/portal-account")
                        .param("username", "member42")
                        .param("temporaryPassword", "TempPassword#2026")
                        .with(user("admin-account").roles("ADMIN")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/members/edit/42"));

        verify(users).createMemberAccount(42L, "member42", "TempPassword#2026", "admin-account");
    }
}
