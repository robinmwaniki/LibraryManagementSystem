package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
 
@WebMvcTest(DigitalReaderDashboardController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalReaderDashboardControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void dashboardRequiresAnAuthenticatedDigitalReader() throws Exception {
        mockMvc.perform(get("/reader/dashboard"))
                .andExpect(status().isUnauthorized());

        for (var identity : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                user("member").roles("MEMBER"),
                user("librarian").roles("LIBRARIAN"),
                user("admin").roles("ADMIN"),
                user("hr").roles("HR")
        }) {
            mockMvc.perform(get("/reader/dashboard").with(identity))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void digitalReaderCanOpenOnlyTheirOwnDashboard() throws Exception {
        mockMvc.perform(get("/reader/dashboard").with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(status().isOk())
                .andExpect(view().name("reader/dashboard"))
                .andExpect(model().attribute("username", "digital-reader"));
    }
}
