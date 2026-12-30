package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.service.DigitalLoanService;
import com.example.librarymanagementsystem.service.DigitalReadingProgressService;
import com.example.librarymanagementsystem.service.DigitalTitleService;
import com.example.librarymanagementsystem.service.LibraryUserService;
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
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalLibraryWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalLibraryWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean private DigitalTitleService titles;
    @MockBean private DigitalReadingProgressService progress;
    @MockBean private DigitalLoanService loans;
    @MockBean private LibraryUserService users;

    @Test
    void digitalCatalogueRejectsAnonymousStaffAndCrossRoleRouteAccess() throws Exception {
        clearInvocations(titles, progress, loans, users);
        mockMvc.perform(get("/reader/digital-library"))
                .andExpect(status().isUnauthorized());

        for (var identity : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                user("admin").roles("ADMIN"),
                user("librarian").roles("LIBRARIAN"),
                user("hr").roles("HR"),
                user("member").roles("MEMBER")
        }) {
            mockMvc.perform(get("/reader/digital-library").with(identity))
                    .andExpect(status().isForbidden());
        }

        mockMvc.perform(get("/member/digital-library")
                        .with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(titles, progress, loans, users);
    }

    @Test
    void digitalReaderCatalogueUsesTheAuthenticatedAccountAndReaderRoute() throws Exception {
        clearInvocations(titles, progress, loans, users);
        LibraryUser account = new LibraryUser();
        account.setUsername("digital-reader");
        account.setMember(null);
        when(users.requireDigitalReaderAccountForUsername("digital-reader")).thenReturn(account);
        when(titles.search(eq("science"), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/reader/digital-library")
                        .param("search", "  science  ")
                        .param("page", "0")
                        .with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-library"))
                .andExpect(model().attribute("digitalReaderOnly", true))
                .andExpect(model().attribute("catalogueUrl", "/reader/digital-library"))
                .andExpect(model().attribute("readerBasePath", "/reader/digital-library"))
                .andExpect(model().attribute("search", "science"))
                .andExpect(model().attributeExists("titles"));

        verify(users).requireDigitalReaderAccountForUsername("digital-reader");
        verify(titles).search(eq("science"), any(Pageable.class));
        verifyNoInteractions(progress, loans);
        verifyNoMoreInteractions(users, titles);
    }

    @Test
    void activeMemberCatalogueUsesTheMemberRouteAndLinkedMemberRecord() throws Exception {
        clearInvocations(titles, progress, loans, users);
        LibraryUser account = new LibraryUser();
        account.setUsername("member-account");
        account.setMember(new Member());
        when(users.requireDigitalReaderAccountForUsername("member-account")).thenReturn(account);
        when(titles.search(eq(""), any(Pageable.class))).thenReturn(Page.empty());

        mockMvc.perform(get("/member/digital-library")
                        .with(user("member-account").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-library"))
                .andExpect(model().attribute("digitalReaderOnly", false))
                .andExpect(model().attribute("catalogueUrl", "/member/digital-library"));

        verify(users).requireDigitalReaderAccountForUsername("member-account");
        verify(titles).search(eq(""), any(Pageable.class));
        verifyNoInteractions(progress, loans);
        verifyNoMoreInteractions(users, titles);
    }
}
