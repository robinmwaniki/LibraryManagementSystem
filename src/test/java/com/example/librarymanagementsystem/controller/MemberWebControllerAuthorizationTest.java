package com.example.librarymanagementsystem.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MemberWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void anonymousUsersCannotAccessMemberAdministrationPagesOrActions() throws Exception {
        mockMvc.perform(get("/members"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/members/add"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/members/delete/7").with(csrf()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void membersAndUnrelatedStaffCannotAccessMemberAdministrationPagesOrActions() throws Exception {
        mockMvc.perform(get("/members").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/members/add").with(user("hr").roles("HR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/members/delete/7")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorsAndLibrariansCanOpenMemberAdministrationPages() throws Exception {
        mockMvc.perform(get("/members").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("members/list"))
                .andExpect(model().attributeExists("members", "pageSize", "librarySettings"));

        mockMvc.perform(get("/members/add").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("members/add"))
                .andExpect(model().attributeExists("member"));
    }

    @Test
    void memberDeletionRequiresAnAuthorizedLibraryRoleAndCsrf() throws Exception {
        mockMvc.perform(post("/members/delete/7")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/members/delete/7")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/members"));
    }
}
