package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.dto.DigitalTitleRequest;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import com.example.librarymanagementsystem.service.DigitalContentService;
import com.example.librarymanagementsystem.service.DigitalTitleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalLibraryManagementWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalLibraryManagementWebControllerTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private DigitalTitleService titles;
    @MockBean private DigitalTitleRepository digitalTitles;
    @MockBean private DigitalContentService content;

    @Test
    void onlyLibraryStaffCanOpenDigitalTitleManagement() throws Exception {
        mockMvc.perform(get("/digital-library/manage")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/digital-library/manage").with(user("reader").roles("MEMBER")))
                .andExpect(status().isForbidden());
        when(digitalTitles.findAll(any(Pageable.class))).thenReturn(Page.empty());
        mockMvc.perform(get("/digital-library/manage").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("staff/digital-library-manage"))
                .andExpect(model().attributeExists("titles", "titleForm", "formats", "rightsStatuses"));
    }

    @Test
    void librarianCanCreateLicensedTitleWithExplicitLoanTerms() throws Exception {
        when(titles.create(any(DigitalTitleRequest.class))).thenReturn(new DigitalTitle());
        mockMvc.perform(post("/digital-library/manage/titles")
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf())
                        .param("title", "Licensed title")
                        .param("author", "Author")
                        .param("format", "PDF")
                        .param("rightsStatus", "LIBRARY_LICENSED")
                        .param("rightsEvidenceUrl", "https://rights.example.org/licence")
                        .param("loanPeriodDays", "14")
                        .param("maxConcurrentReaders", "3"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-library/manage"));

        org.mockito.ArgumentCaptor<DigitalTitleRequest> request =
                org.mockito.ArgumentCaptor.forClass(DigitalTitleRequest.class);
        verify(titles).create(request.capture());
        assert request.getValue().getLoanPeriodDays() == 14;
        assert request.getValue().getMaxConcurrentReaders() == 3;
    }

    @Test
    void librarianCanRemoveStoredDigitalContentThroughTheProtectedWorkflow() throws Exception {
        mockMvc.perform(post("/digital-library/manage/9/remove-content")
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-library/manage"));
        verify(content).remove(9L, "librarian");
    }

    @Test
    void membersCannotRemoveStoredDigitalContent() throws Exception {
        mockMvc.perform(post("/digital-library/manage/9/remove-content")
                        .with(user("reader").roles("MEMBER")).with(csrf()))
                .andExpect(status().isForbidden());
        verify(content, never()).remove(anyLong(), anyString());
    }

    @Test
    void librarianCanUploadOnlyThroughTheProtectedStaffWorkflow() throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "book.pdf", "application/pdf",
                "%PDF-1.7 test".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        mockMvc.perform(multipart("/digital-library/manage/9/upload").file(file)
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/digital-library/manage"));
        verify(content).upload(eq(9L), any(), eq("librarian"));
    }
}
