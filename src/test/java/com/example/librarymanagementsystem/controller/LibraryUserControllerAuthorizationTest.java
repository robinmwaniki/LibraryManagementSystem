package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.service.LibraryUserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(LibraryUserController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class LibraryUserControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private LibraryUserService userService;

    @BeforeEach
    void clearBootstrapRunnerInvocation() {
        clearInvocations(userService);
    }

    @Test
    void anonymousAndNonAdminUsersCannotAccessAnyStaffAccountManagementRoute() throws Exception {
        List<MockHttpServletRequestBuilder> requests = managementRequests();
        for (MockHttpServletRequestBuilder request : requests) {
            mockMvc.perform(request.accept(MediaType.APPLICATION_JSON).with(csrf()))
                    .andExpect(status().isUnauthorized());
        }

        for (String[] identity : new String[][]{
                {"member", "MEMBER"}, {"librarian", "LIBRARIAN"}, {"hr", "HR"}
        }) {
            for (MockHttpServletRequestBuilder request : managementRequests()) {
                mockMvc.perform(request.accept(MediaType.APPLICATION_JSON)
                                .with(user(identity[0]).roles(identity[1])).with(csrf()))
                        .andExpect(status().isForbidden());
            }
        }

        verifyNoInteractions(userService);
    }

    @Test
    void administratorCanReachStaffAccountManagementRoutes() throws Exception {
        LibraryUser target = new LibraryUser();
        target.setId(1L);
        target.setUsername("target-librarian");
        target.setRole(LibraryUser.Role.LIBRARIAN);
        target.setEnabled(true);
        when(userService.findAll()).thenReturn(List.of(target));
        when(userService.create(eq("new-librarian"), eq("long-enough-password"), eq(LibraryUser.Role.LIBRARIAN)))
                .thenReturn(target);
        when(userService.updateRole(1L, LibraryUser.Role.ADMIN, "admin")).thenReturn(target);
        when(userService.setEnabled(1L, false, "admin")).thenReturn(target);

        mockMvc.perform(get("/users").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("users/list"));
        mockMvc.perform(post("/users").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("username", "new-librarian")
                        .param("password", "long-enough-password")
                        .param("role", "LIBRARIAN"))
                .andExpect(redirectedUrl("/users"));
        mockMvc.perform(post("/users/1/role").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("role", "ADMIN"))
                .andExpect(redirectedUrl("/users"));
        mockMvc.perform(post("/users/1/status").with(user("admin").roles("ADMIN")).with(csrf())
                        .param("enabled", "false"))
                .andExpect(redirectedUrl("/users"));

        verify(userService, times(2)).findAll();
        verify(userService).create("new-librarian", "long-enough-password", LibraryUser.Role.LIBRARIAN);
        verify(userService).updateRole(1L, LibraryUser.Role.ADMIN, "admin");
        verify(userService).setEnabled(1L, false, "admin");
        verifyNoMoreInteractions(userService);
    }

    private List<MockHttpServletRequestBuilder> managementRequests() {
        return List.of(
                get("/users"),
                post("/users").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", "new-librarian")
                        .param("password", "long-enough-password")
                        .param("role", "LIBRARIAN"),
                post("/users/1/role").param("role", "LIBRARIAN"),
                post("/users/1/status").param("enabled", "false")
        );
    }
}
