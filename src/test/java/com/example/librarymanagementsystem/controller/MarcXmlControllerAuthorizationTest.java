package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.MarcXmlService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Exercises the real security filter chain and method security around MARCXML export.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MarcXmlControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MarcXmlService marcXmlService;

    @Test
    void administratorCanExportMarcXml() throws Exception {
        when(marcXmlService.exportCollection()).thenReturn("<collection/>");

        mockMvc.perform(get("/api/books/marcxml/export")
                        .with(SecurityMockMvcRequestPostProcessors.user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_XML))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"catalogue-marcxml.xml\""))
                .andExpect(content().string("<collection/>"));
    }

    @Test
    void librarianCanExportMarcXml() throws Exception {
        when(marcXmlService.exportCollection()).thenReturn("<collection/>");

        mockMvc.perform(get("/api/books/marcxml/export")
                        .with(SecurityMockMvcRequestPostProcessors.user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk());
    }

    @Test
    void memberCannotExportMarcXml() throws Exception {
        mockMvc.perform(get("/api/books/marcxml/export")
                        .with(SecurityMockMvcRequestPostProcessors.user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void unrelatedStaffRoleCannotExportMarcXml() throws Exception {
        mockMvc.perform(get("/api/books/marcxml/export")
                        .with(SecurityMockMvcRequestPostProcessors.user("hr-user").roles("HR_MANAGER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousVisitorCannotExportMarcXml() throws Exception {
        mockMvc.perform(get("/api/books/marcxml/export"))
                .andExpect(status().isUnauthorized());
    }
}
