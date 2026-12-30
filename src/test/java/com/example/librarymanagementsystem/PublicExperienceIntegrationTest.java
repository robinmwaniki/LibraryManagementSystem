package com.example.librarymanagementsystem;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

/**
 * Regression coverage for the public entry point and authentication experience.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PublicExperienceIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void landingPageIsPublicAndDoesNotRequireAnAuthenticatedSession() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().isOk())
                .andExpect(view().name("landing"))
                .andExpect(content().string(containsString("Open a world of")))
                .andExpect(content().string(containsString("Explore what’s inside")));
    }

    @Test
    void loginPageProvidesAnAccessibleNonSubmittingPasswordVisibilityControl() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(view().name("login"))
                .andExpect(content().string(containsString("type=\"button\" data-password-toggle=\"password\"")))
                .andExpect(content().string(containsString("aria-label=\"Show password\"")))
                .andExpect(content().string(containsString("aria-pressed=\"false\"")))
                .andExpect(content().string(containsString("/js/password-toggle.js")));
    }

    @Test
    void memberRegistrationPageIsPublicAndExplainsAdministratorApproval() throws Exception {
        mockMvc.perform(get("/register"))
                .andExpect(status().isOk())
                .andExpect(view().name("register"))
                .andExpect(content().string(containsString("Library membership ID")))
                .andExpect(content().string(containsString("administrator must approve")));
    }

    @Test
    void signInPageLinksToMemberRegistration() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Request member portal access")))
                .andExpect(content().string(containsString("/register")));
    }

    @Test
    void digitalLibraryStylesheetIsPubliclyServedWithMemberPageRules() throws Exception {
        mockMvc.perform(get("/css/style.css").param("v", "20261230"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(".member-page")))
                .andExpect(content().string(containsString(".member-self-service")))
                .andExpect(content().string(containsString(".member-page-heading")));
    }

    @Test
    void staffDashboardRemainsProtectedFromAnonymousVisitors() throws Exception {
        mockMvc.perform(get("/dashboard"))
                .andExpect(status().isUnauthorized());
    }
}
