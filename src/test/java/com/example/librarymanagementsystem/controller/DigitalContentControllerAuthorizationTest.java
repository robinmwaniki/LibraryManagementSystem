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
                        .with(user("hr").roles("HR")).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(multipart("/api/digital-titles/12/content").file(file)
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(multipart("/api/digital-titles/12/content").file(file)
                        .with(user("admin").roles("ADMIN")).with(csrf()))
                .andExpect(status().isNoContent());

        mockMvc.perform(multipart("/api/digital-titles/12/content").file(file).with(csrf()))
                .andExpect(status().isUnauthorized());

        verify(content).upload(eq(12L), any(), eq("librarian"));
        verify(content).upload(eq(12L), any(), eq("admin"));
    }

    @Test
    void digitalFileUploadRequiresCsrfProtection() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "title.pdf", "application/pdf",
                "%PDF-1.7 sample".getBytes(java.nio.charset.StandardCharsets.US_ASCII));

        mockMvc.perform(multipart("/api/digital-titles/12/content").file(file)
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(content);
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
    void verifiedDigitalReadersCanStreamAuthorizedDigitalFiles() throws Exception {
        when(content.openForMember(23L, "digital-reader")).thenReturn(new DigitalContentService.Content(
                new ByteArrayInputStream("PDF data".getBytes(java.nio.charset.StandardCharsets.UTF_8)),
                "application/pdf", 8L, "application/pdf", 23L, DigitalTitle.Format.PDF));

        mockMvc.perform(get("/api/digital-titles/23/content")
                        .with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(request().asyncStarted());

        verify(content).openForMember(23L, "digital-reader");
    }

    @Test
    void streamsPdfWithPrivateResponseHeadersAndTheExpectedBytes() throws Exception {
        byte[] pdf = "%PDF-1.7".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        when(content.openForMember(21L, "member")).thenReturn(new DigitalContentService.Content(
                new ByteArrayInputStream(pdf), "application/pdf", pdf.length,
                "application/pdf", 21L, DigitalTitle.Format.PDF));

        var pending = mockMvc.perform(get("/api/digital-titles/21/content")
                        .with(user("member").roles("MEMBER")))
                .andExpect(request().asyncStarted())
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/pdf"))
                .andExpect(header().longValue("Content-Length", pdf.length))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("inline"),
                        org.hamcrest.Matchers.containsString("digital-title-21.pdf"))))
                .andReturn();

        mockMvc.perform(asyncDispatch(pending))
                .andExpect(status().isOk())
                .andExpect(content().bytes(pdf));

        verify(content).openForMember(21L, "member");
    }

    @Test
    void streamsEpubWithPrivateResponseHeadersAndTheExpectedBytes() throws Exception {
        byte[] epub = "EPUB bytes".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        when(content.openForMember(22L, "member")).thenReturn(new DigitalContentService.Content(
                new ByteArrayInputStream(epub), "application/epub+zip", epub.length,
                "application/epub+zip", 22L, DigitalTitle.Format.EPUB));

        var pending = mockMvc.perform(get("/api/digital-titles/22/content")
                        .with(user("member").roles("MEMBER")))
                .andExpect(request().asyncStarted())
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/epub+zip"))
                .andExpect(header().longValue("Content-Length", epub.length))
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.allOf(
                        org.hamcrest.Matchers.containsString("inline"),
                        org.hamcrest.Matchers.containsString("digital-title-22.epub"))))
                .andReturn();

        mockMvc.perform(asyncDispatch(pending))
                .andExpect(status().isOk())
                .andExpect(content().bytes(epub));

        verify(content).openForMember(22L, "member");
    }

    @Test
    void servesAuthenticatedPartialContentWithCorrectRangeHeaders() throws Exception {
        byte[] partial = "PDF ".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        when(content.openForMember(21L, "member", "bytes=0-3")).thenReturn(
                new DigitalContentService.Content(new ByteArrayInputStream(partial), "application/pdf",
                        4L, "application/pdf", 21L, DigitalTitle.Format.PDF, 100L, 0L, 3L));

        var pending = mockMvc.perform(get("/api/digital-titles/21/content")
                        .header("Range", "bytes=0-3").with(user("member").roles("MEMBER")))
                .andExpect(request().asyncStarted())
                .andExpect(status().isPartialContent())
                .andExpect(header().string("Accept-Ranges", "bytes"))
                .andExpect(header().string("Content-Range", "bytes 0-3/100"))
                .andExpect(header().longValue("Content-Length", 4L))
                .andReturn();

        mockMvc.perform(asyncDispatch(pending))
                .andExpect(status().isPartialContent())
                .andExpect(content().bytes(partial));
        verify(content).openForMember(21L, "member", "bytes=0-3");
    }

    @Test
    void returns416ForAnUnsatisfiableRangeWithoutOpeningContentStream() throws Exception {
        when(content.openForMember(21L, "member", "bytes=100-200"))
                .thenThrow(new DigitalContentService.InvalidByteRangeException(100L));

        mockMvc.perform(get("/api/digital-titles/21/content")
                        .header("Range", "bytes=100-200").with(user("member").roles("MEMBER")))
                .andExpect(status().isRequestedRangeNotSatisfiable())
                .andExpect(header().string("Content-Range", "bytes */100"))
                .andExpect(header().string("Accept-Ranges", "bytes"));

        verify(content).openForMember(21L, "member", "bytes=100-200");
    }

    @Test
    void anonymousVisitorsCannotReadDigitalFiles() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/content"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(content);
    }
}
