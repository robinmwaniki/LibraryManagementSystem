package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.service.DigitalContentService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalContentController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalContentControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private DigitalContentService content;

    @Test
    void onlyAdministratorsAndLibrariansCanUploadDigitalFiles() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "title.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        mockMvc.perform(multipart("/api/digital-titles/12/content").file(file)
                        .with(user("member").roles("MEMBER")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/digital-titles/12/content").file(file)
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().isNoContent());

        verify(content).upload(eq(12L), any());
    }

    @Test
    void onlyMembersCanReadDigitalFiles() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/content")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        when(content.openForMember(12L, "member")).thenReturn(new DigitalContentService.Content(
                new ByteArrayInputStream("PDF data".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "application/pdf", 8L, "application/pdf", 12L, DigitalTitle.Format.PDF));

        mockMvc.perform(get("/api/digital-titles/12/content")
                        .with(user("member").roles("MEMBER")))
                .andExpect(request().asyncStarted());

        when(content.openForMember(13L, "member")).thenReturn(new DigitalContentService.Content(
                new ByteArrayInputStream("EPUB data".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "application/epub+zip", 9L, "application/epub+zip", 13L, DigitalTitle.Format.EPUB));
        mockMvc.perform(get("/api/digital-titles/13/content")
                        .with(user("member").roles("MEMBER")))
                .andExpect(request().asyncStarted());

        verify(content).openForMember(12L, "member");
        verify(content).openForMember(13L, "member");
    }

    @Test
    void anonymousVisitorsCannotReadDigitalFiles() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/content"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(content);
    }
}
