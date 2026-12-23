package com.example.librarymanagementsystem.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies the serials API is available to library staff only.
 * Keep this integration test at the HTTP boundary so controller-level
 * method security and the configured filter chain are both exercised.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SerialsControllerAuthorizationTest {
    private static final String ISSUE_LIST = "/api/serials/subscriptions/1/issues";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void administratorCanAccessSerialIssueEndpoint() throws Exception {
        mockMvc.perform(get(ISSUE_LIST)
                        .with(SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
    }

    @Test
    void librarianCanAccessSerialIssueEndpoint() throws Exception {
        mockMvc.perform(get(ISSUE_LIST)
                        .with(SecurityMockMvcRequestPostProcessors.user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk());
    }

    @Test
    void memberCannotAccessSerialIssueEndpoint() throws Exception {
        mockMvc.perform(get(ISSUE_LIST)
                        .with(SecurityMockMvcRequestPostProcessors.user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unrelatedStaffRoleCannotAccessSerialIssueEndpoint() throws Exception {
        mockMvc.perform(get(ISSUE_LIST)
                        .with(SecurityMockMvcRequestPostProcessors.user("hr-user").roles("HR_MANAGER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousVisitorCannotAccessSerialIssueEndpoint() throws Exception {
        mockMvc.perform(get(ISSUE_LIST))
                .andExpect(status().isUnauthorized());
    }
}
