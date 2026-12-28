package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AuditController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class AuditControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuditLogRepository auditLogRepository;

    @Test
    void anonymousUsersCannotReadOrExportAuditHistory() throws Exception {
        mockMvc.perform(get("/audit"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/audit/export.csv"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void membersAndHrUsersCannotReadOrExportAuditHistory() throws Exception {
        for (var identity : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                user("member").roles("MEMBER"),
                user("hr").roles("HR"),
                user("librarian").roles("LIBRARIAN")
        }) {
            mockMvc.perform(get("/audit").with(identity))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/audit/export.csv").with(identity))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void administratorsCanReadAndExportAuditHistory() throws Exception {
        when(auditLogRepository.search(any(), any(), any(), any(), any(), any(), any()))
                .thenReturn(Page.empty());

        mockMvc.perform(get("/audit").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("audit"))
                .andExpect(model().attributeExists("entries", "pageSize", "invalidRange"));

        mockMvc.perform(get("/audit/export.csv").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(header().string("X-Export-Truncated", "false"));

        verify(auditLogRepository, times(2))
                .search(any(), any(), any(), any(), any(), any(), any());
        verifyNoMoreInteractions(auditLogRepository);
    }
}
