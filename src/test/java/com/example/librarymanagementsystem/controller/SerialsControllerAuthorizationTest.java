package com.example.librarymanagementsystem.controller;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import com.example.librarymanagementsystem.model.SerialIssue;
import com.example.librarymanagementsystem.model.SerialSubscription;
import com.example.librarymanagementsystem.repository.SerialIssueRepository;
import com.example.librarymanagementsystem.service.SerialsService;
import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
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

    @MockBean
    private SerialsService serialsService;

    @MockBean
    private SerialIssueRepository issueRepository;

    @Test
    void administratorsAndLibrariansCanInvokeEverySerialsWorkflowEndpoint() throws Exception {
        when(serialsService.createSubscription(any())).thenReturn(new SerialSubscription());
        when(serialsService.scheduleIssue(eq(1L), any())).thenReturn(new SerialIssue());
        when(issueRepository.findBySubscriptionIdOrderByExpectedDateAscIdAsc(1L)).thenReturn(List.of());
        when(serialsService.receiveIssue(1L, 1L, LocalDate.of(2026, 1, 16))).thenReturn(new SerialIssue());
        when(serialsService.markMissing(1L, 1L, "Not delivered")).thenReturn(new SerialIssue());
        when(serialsService.claimMissingIssue(1L, 1L, "CLAIM-2026-01", "Publisher contacted"))
                .thenReturn(new SerialIssue());

        for (String[] identity : List.of(new String[]{"admin", "ADMIN"}, new String[]{"librarian", "LIBRARIAN"})) {
            RequestPostProcessor principal = user(identity[0]).roles(identity[1]);
            mockMvc.perform(post("/api/serials/subscriptions").with(principal).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"title\":\"Science Weekly\",\"startDate\":\"2026-01-01\",\"frequency\":\"MONTHLY\"}"))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/serials/subscriptions/1/issues").with(principal).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"issueNumber\":\"2026-01\",\"expectedDate\":\"2026-01-15\"}"))
                    .andExpect(status().isCreated());
            mockMvc.perform(get(ISSUE_LIST).with(principal)).andExpect(status().isOk());
            mockMvc.perform(post("/api/serials/subscriptions/1/issues/1/receive")
                            .with(principal).with(csrf()).param("receivedDate", "2026-01-16"))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/serials/subscriptions/1/issues/1/missing")
                            .with(principal).with(csrf()).param("note", "Not delivered"))
                    .andExpect(status().isOk());
            mockMvc.perform(post("/api/serials/subscriptions/1/issues/1/claim")
                            .with(principal).with(csrf()).param("reference", "CLAIM-2026-01")
                            .param("note", "Publisher contacted"))
                    .andExpect(status().isOk());
        }

        verify(serialsService, times(2)).createSubscription(any());
        verify(serialsService, times(2)).scheduleIssue(eq(1L), any());
        verify(issueRepository, times(2)).findBySubscriptionIdOrderByExpectedDateAscIdAsc(1L);
        verify(serialsService, times(2)).receiveIssue(1L, 1L, LocalDate.of(2026, 1, 16));
        verify(serialsService, times(2)).markMissing(1L, 1L, "Not delivered");
        verify(serialsService, times(2)).claimMissingIssue(1L, 1L, "CLAIM-2026-01", "Publisher contacted");
        verifyNoMoreInteractions(serialsService, issueRepository);
    }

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
        verifyNoInteractions(serialsService, issueRepository);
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
