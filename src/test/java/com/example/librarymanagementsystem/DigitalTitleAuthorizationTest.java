package com.example.librarymanagementsystem;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Digital catalogue metadata is readable by authenticated members, while
 * catalogue administration remains restricted to staff roles.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@WithMockUser(roles = "MEMBER")
class DigitalTitleAuthorizationTest {

    private static final String VALID_TITLE = """
            {
              "title": "Public-domain test title",
              "author": "Test Author",
              "description": "Metadata-only authorization fixture",
              "language": "en",
              "format": "PDF",
              "rightsStatus": "PUBLIC_DOMAIN",
              "rightsEvidenceUrl": "https://example.org/rights/record"
            }
            """;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void authenticatedMemberCanBrowseDigitalTitleMetadata() throws Exception {
        mockMvc.perform(get("/api/digital-titles"))
                .andExpect(status().isOk());
    }


    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void librarianCannotReadMemberScopedDigitalProgress() throws Exception {
        mockMvc.perform(get("/api/digital-titles/1/progress"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void librarianCannotWriteMemberScopedDigitalProgress() throws Exception {
        mockMvc.perform(put("/api/digital-titles/1/progress").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\\"pageNumber\\":3}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void librarianCannotReadMemberScopedDigitalBookmarks() throws Exception {
        mockMvc.perform(get("/api/digital-titles/1/bookmarks"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void librarianCannotCreateMemberScopedDigitalBookmarks() throws Exception {
        mockMvc.perform(post("/api/digital-titles/1/bookmarks").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\\"pageNumber\\":3,\\"label\\":\\"Chapter 1\\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "LIBRARIAN")
    void librarianCannotDeleteMemberScopedDigitalBookmarks() throws Exception {
        mockMvc.perform(delete("/api/digital-titles/1/bookmarks/1").with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberCannotCreateDigitalTitle() throws Exception {
        mockMvc.perform(post("/api/digital-titles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_TITLE))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberCannotUpdateDigitalTitle() throws Exception {
        mockMvc.perform(put("/api/digital-titles/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_TITLE))
                .andExpect(status().isForbidden());
    }

    @Test
    void memberCannotArchiveDigitalTitle() throws Exception {
        mockMvc.perform(delete("/api/digital-titles/1"))
                .andExpect(status().isForbidden());
    }
}
