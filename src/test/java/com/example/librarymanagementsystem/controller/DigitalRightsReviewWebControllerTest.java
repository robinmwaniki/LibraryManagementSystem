package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalRightsReviewWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalRightsReviewWebControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private DigitalRightsReviewService service;

    @Test
    void rightsReviewPageIsAvailableOnlyToAdministrators() throws Exception {
        mockMvc.perform(get("/digital-library/rights-review"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/digital-library/rights-review")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());
        when(service.queue(any(), any())).thenReturn(Page.empty());
        mockMvc.perform(get("/digital-library/rights-review")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/digital-rights-review"));
        verify(service).queue(eq(com.example.librarymanagementsystem.model.DigitalTitle.RightsReviewStatus.PENDING),
                org.mockito.ArgumentMatchers.any());
    }
}
