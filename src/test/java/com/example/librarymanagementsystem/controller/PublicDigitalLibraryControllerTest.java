package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.DigitalTitleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(PublicDigitalLibraryController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class PublicDigitalLibraryControllerTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DigitalTitleService titles;

    @Test
    void anonymousVisitorsCanBrowsePublicDigitalLibrary() throws Exception {
        when(titles.searchPubliclyDiscoverable(any(), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/explore"))
                .andExpect(status().isOk())
                .andExpect(view().name("public-digital-library"))
                .andExpect(model().attribute("search", ""));

        verify(titles).searchPubliclyDiscoverable(eq(""), any(Pageable.class));
    }

    @Test
    void publicSearchIsTrimmedAndBoundedAndPageIsClamped() throws Exception {
        when(titles.searchPubliclyDiscoverable(any(), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/explore")
                        .param("search", "  " + "spring".repeat(30) + "  ")
                        .param("page", "-4"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("search", "spring".repeat(20)));

        var pageable = org.mockito.ArgumentCaptor.forClass(Pageable.class);
        verify(titles).searchPubliclyDiscoverable(eq("spring".repeat(20)), pageable.capture());
        org.junit.jupiter.api.Assertions.assertEquals(0, pageable.getValue().getPageNumber());
        org.junit.jupiter.api.Assertions.assertEquals(12, pageable.getValue().getPageSize());
    }

    @Test
    void publicBrowsingDoesNotUseMemberAccountOrReadingServices() throws Exception {
        when(titles.searchPubliclyDiscoverable(any(), any(Pageable.class))).thenReturn(Page.empty());
        mockMvc.perform(get("/explore")).andExpect(status().isOk());
        // This controller has no dependency on member, loan, bookmark, or content services.
        verify(titles).searchPubliclyDiscoverable(any(), any(Pageable.class));
    }
}
