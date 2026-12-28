package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.client.RestClient;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(IsbnLookupController.class)
@Import({SecurityConfig.class, IsbnLookupControllerAuthorizationTest.RestClientTestConfiguration.class})
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password",
        "library.isbn.lookup.enabled=true"
})
class IsbnLookupControllerAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void anonymousUsersCannotCallIsbnMetadataLookup() throws Exception {
        mockMvc.perform(get("/api/isbn/not-an-isbn"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedRolesCanReachLookupAndInvalidInputIsRejectedBeforeProviderAccess() throws Exception {
        for (String role : new String[] {"ADMIN", "LIBRARIAN", "MEMBER", "HR"}) {
            mockMvc.perform(get("/api/isbn/not-an-isbn")
                            .with(user(role.toLowerCase()).roles(role)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").isNotEmpty());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class RestClientTestConfiguration {
        @Bean
        @Primary
        RestClient.Builder restClientBuilder() {
            return RestClient.builder();
        }
    }
}
