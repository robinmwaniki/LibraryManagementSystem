package com.example.librarymanagementsystem;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Ensures interactive API documentation is not exposed in the default runtime profile.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiExposureIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void openApiDocumentIsDisabledByDefault() throws Exception {
        mockMvc.perform(get("/v3/api-docs")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic("test-admin", "test-password"))
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound());
    }

    @Test
    void swaggerUiIsDisabledByDefault() throws Exception {
        mockMvc.perform(get("/swagger-ui/index.html")
                        .with(SecurityMockMvcRequestPostProcessors.httpBasic("test-admin", "test-password")))
                .andExpect(status().isNotFound());
    }
}
