package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.service.LibraryUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = {LibraryUserController.class, MemberPortalAccountController.class})
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class AccountManagementAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private LibraryUserService userService;

    @BeforeEach
    void clearStartupInteractions() {
        clearInvocations(userService);
    }

    @Test
    void onlyAdministratorsCanViewStaffAccounts() throws Exception {
        when(userService.findAll()).thenReturn(List.of());

        mockMvc.perform(get("/users").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/users").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/users").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/users"))
                .andExpect(status().isUnauthorized());

        verify(userService).findAll();
        verifyNoMoreInteractions(userService);
    }

    @Test
    void onlyAdministratorsCanCreateStaffAccounts() throws Exception {
        mockMvc.perform(post("/users")
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf())
                        .param("username", "new-staff")
                        .param("password", "long-enough-password")
                        .param("role", "LIBRARIAN"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/users")
                        .with(user("member").roles("MEMBER")).with(csrf())
                        .param("username", "new-staff")
                        .param("password", "long-enough-password")
                        .param("role", "LIBRARIAN"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/users")
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .param("username", "new-staff")
                        .param("password", "long-enough-password")
                        .param("role", "LIBRARIAN"))
                .andExpect(status().is3xxRedirection());

        verify(userService).create("new-staff", "long-enough-password", LibraryUser.Role.LIBRARIAN);
        verifyNoMoreInteractions(userService);
    }

    @Test
    void librarianAndMemberCannotProvisionMemberPortalAccounts() throws Exception {
        for (var requestUser : List.of(
                user("librarian").roles("LIBRARIAN"),
                user("member").roles("MEMBER"))) {
            mockMvc.perform(post("/members/27/portal-account")
                            .with(requestUser).with(csrf())
                            .param("username", "member-27")
                            .param("temporaryPassword", "temporary-password-27"))
                    .andExpect(status().isForbidden());
        }

        verify(userService, never()).createMemberAccount(anyLong(), anyString(), anyString(), anyString());
    }

    @Test
    void administratorCanProvisionMemberPortalAccount() throws Exception {
        mockMvc.perform(post("/members/27/portal-account")
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .param("username", "member-27")
                        .param("temporaryPassword", "temporary-password-27"))
                .andExpect(status().is3xxRedirection());

        verify(userService).createMemberAccount(27L, "member-27", "temporary-password-27", "admin");
        verifyNoMoreInteractions(userService);
    }
}
