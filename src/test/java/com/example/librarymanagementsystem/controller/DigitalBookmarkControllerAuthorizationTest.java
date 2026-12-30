package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.DigitalBookmarkService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalBookmarkController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalBookmarkControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private DigitalBookmarkService service;

    @Test
    void anonymousVisitorsCannotListBookmarks() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/bookmarks"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(service);
    }

    @Test
    void staffCannotAccessMemberBookmarks() throws Exception {
        mockMvc.perform(get("/api/digital-titles/12/bookmarks")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/digital-titles/12/bookmarks")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(service);
    }

    @Test
    void authenticatedMemberCanListOwnEpubBookmarks() throws Exception {
        when(service.listEpub("member", 12L)).thenReturn(List.of());
        mockMvc.perform(get("/api/digital-titles/12/bookmarks/epub")
                        .with(user("member").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
        verify(service).listEpub("member", 12L);
    }

    @Test
    void verifiedDigitalReaderCanListOwnBookmarks() throws Exception {
        when(service.list("digital-reader", 12L)).thenReturn(List.of());
        mockMvc.perform(get("/api/digital-titles/12/bookmarks")
                        .with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));
        verify(service).list("digital-reader", 12L);
    }

    @Test
    void authenticatedMemberCanListOwnBookmarks() throws Exception {
        when(service.list("member", 12L)).thenReturn(List.of());

        mockMvc.perform(get("/api/digital-titles/12/bookmarks")
                        .with(user("member").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(service).list("member", 12L);
    }
}
