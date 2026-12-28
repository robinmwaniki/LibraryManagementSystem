package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.service.DigitalRightsReviewService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalRightsReviewController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalRightsReviewControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private DigitalRightsReviewService service;

    @Test
    void onlyAdministratorsCanViewRightsReviewQueue() throws Exception {
        mockMvc.perform(get("/api/digital-rights-review"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/digital-rights-review").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());
        when(service.queue(eq(DigitalTitle.RightsReviewStatus.PENDING), any())).thenReturn(Page.empty());
        mockMvc.perform(get("/api/digital-rights-review").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        verify(service).queue(eq(DigitalTitle.RightsReviewStatus.PENDING), any());
    }

    @Test
    void onlyAdministratorsCanSubmitRightsReviewDecisions() throws Exception {
        String body = "{\"decision\":\"APPROVED\",\"notes\":\"Evidence checked\"}";
        mockMvc.perform(post("/api/digital-rights-review/9").with(user("member").roles("MEMBER"))
                        .with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/digital-rights-review/9").with(user("admin").roles("ADMIN"))
                        .with(csrf()).contentType("application/json").content(body))
                .andExpect(status().isOk());
        verify(service).review(9L, DigitalTitle.RightsReviewStatus.APPROVED, "Evidence checked", "admin");
    }
}
