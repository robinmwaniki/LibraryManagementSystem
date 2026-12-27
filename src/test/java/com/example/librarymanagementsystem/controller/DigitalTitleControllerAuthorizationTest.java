package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.service.DigitalTitleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.security.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DigitalTitleController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalTitleControllerAuthorizationTest {
    private static final String VALID_TITLE = """
            {
              "title": "Public-domain test title",
              "author": "Test Author",
              "description": "Authorization test fixture",
              "language": "en",
              "format": "PDF",
              "rightsStatus": "PUBLIC_DOMAIN",
              "rightsEvidenceUrl": "https://example.org/rights"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DigitalTitleService service;

    @Test
    void anonymousVisitorsCannotCreateUpdateOrArchiveDigitalTitles() throws Exception {
        mockMvc.perform(post("/api/digital-titles").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put("/api/digital-titles/7").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/digital-titles/7").with(csrf()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @Test
    void membersCannotCreateUpdateOrArchiveDigitalTitles() throws Exception {
        mockMvc.perform(post("/api/digital-titles").with(user("member").roles("MEMBER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isForbidden());
        mockMvc.perform(put("/api/digital-titles/7").with(user("member").roles("MEMBER")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/digital-titles/7").with(user("member").roles("MEMBER")).with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void librarianCanCreateUpdateAndArchiveDigitalTitles() throws Exception {
        when(service.create(any())).thenReturn(new DigitalTitle());
        when(service.update(eq(7L), any())).thenReturn(new DigitalTitle());

        mockMvc.perform(post("/api/digital-titles").with(user("librarian").roles("LIBRARIAN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/digital-titles/7").with(user("librarian").roles("LIBRARIAN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/digital-titles/7").with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().isNoContent());

        verify(service).create(any());
        verify(service).update(eq(7L), any());
        verify(service).archive(7L);
    }

    @Test
    void administratorCanCreateUpdateAndArchiveDigitalTitles() throws Exception {
        when(service.create(any())).thenReturn(new DigitalTitle());
        when(service.update(eq(9L), any())).thenReturn(new DigitalTitle());

        mockMvc.perform(post("/api/digital-titles").with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isCreated());
        mockMvc.perform(put("/api/digital-titles/9").with(user("admin").roles("ADMIN")).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_TITLE))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/digital-titles/9").with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isNoContent());

        verify(service).create(any());
        verify(service).update(eq(9L), any());
        verify(service).archive(9L);
    }
}
