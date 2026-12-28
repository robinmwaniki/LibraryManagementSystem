package com.example.librarymanagementsystem.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies all serials API routes are restricted to library staff.
 * Keep this at the HTTP boundary so the configured filter chain and method
 * security are both exercised.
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

    @Test
    void anonymousUsersCannotMutateSerialSubscriptionsOrIssues() throws Exception {
        assertSerialWriteRoutesReturnStatus(null, 401);
    }

    @Test
    void membersAndHrUsersCannotMutateSerialSubscriptionsOrIssues() throws Exception {
        assertSerialWriteRoutesReturnStatus(user("member").roles("MEMBER"), 403);
        assertSerialWriteRoutesReturnStatus(user("hr-user").roles("HR_MANAGER"), 403);
    }

    private void assertSerialWriteRoutesReturnStatus(RequestPostProcessor identity, int expectedStatus)
            throws Exception {
        MockHttpServletRequestBuilder[] requests = {
                post("/api/serials/subscriptions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Science Weekly\"}"),
                post("/api/serials/subscriptions/1/issues")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"issueNumber\":\"2026-01\"}"),
                post("/api/serials/subscriptions/1/issues/1/receive"),
                post("/api/serials/subscriptions/1/issues/1/missing"),
                post("/api/serials/subscriptions/1/issues/1/claim?reference=CLAIM-2026-01")
        };

        for (MockHttpServletRequestBuilder request : requests) {
            request.with(csrf());
            if (identity != null) {
                request.with(identity);
            }
            mockMvc.perform(request).andExpect(status().is(expectedStatus));
        }
    }
}
