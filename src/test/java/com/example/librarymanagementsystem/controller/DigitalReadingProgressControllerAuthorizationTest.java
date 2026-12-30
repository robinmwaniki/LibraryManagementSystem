package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.DigitalReadingProgressService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalReadingProgressController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalReadingProgressControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private DigitalReadingProgressService service;

    @Test
    void anonymousVisitorsCannotReadProgress() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/progress"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @Test
    void staffCannotAccessMemberReadingProgress() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/progress")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/digital-titles/12/progress")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void onlyMembersCanReadAndSaveTheirEpubLocation() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/progress/epub"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/digital-titles/12/progress/epub")
                        .with(user("staff").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());
        when(service.getEpubLocation("member", 12L)).thenReturn("epubcfi(/6/4[chapter01]!/4/2/14)");
        mockMvc.perform(get("/api/digital-titles/12/progress/epub")
                        .with(user("member").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cfi").value("epubcfi(/6/4[chapter01]!/4/2/14)"));
        mockMvc.perform(put("/api/digital-titles/12/progress/epub")
                        .with(user("member").roles("MEMBER")).with(csrf())
                        .contentType("application/json")
                        .content("{\"cfi\":\"epubcfi(/6/4[chapter01]!/4/2/14)\"}"))
                .andExpect(status().isOk());
        verify(service).getEpubLocation("member", 12L);
        verify(service).saveEpubLocation(eq("member"), eq(12L), eq("epubcfi(/6/4[chapter01]!/4/2/14)"));
    }

    @Test
    void verifiedDigitalReaderCanReadAndSaveOwnProgress() throws Exception {
        when(service.getPage("digital-reader", 12L)).thenReturn(5);
        when(service.savePage("digital-reader", 12L, 9)).thenReturn(9);
        mockMvc.perform(get("/api/digital-titles/12/progress")
                        .with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"pageNumber\":5}"));
        mockMvc.perform(put("/api/digital-titles/12/progress")
                        .with(user("digital-reader").roles("DIGITAL_READER")).with(csrf())
                        .contentType("application/json")
                        .content("{\"pageNumber\":9}"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"pageNumber\":9}"));
        verify(service).getPage("digital-reader", 12L);
        verify(service).savePage("digital-reader", 12L, 9);
    }

    @Test
    void authenticatedMemberCanReadOwnProgress() throws Exception {
        when(service.getPage("member", 12L)).thenReturn(7);

        mockMvc.perform(get("/api/digital-titles/12/progress")
                        .with(user("member").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"pageNumber\":7}"));

        verify(service).getPage("member", 12L);
    }
}
