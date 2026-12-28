package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.FineLedgerService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MemberWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class MemberWebControllerAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MemberService memberService;

    @MockBean
    private BorrowingService borrowingService;

    @MockBean
    private FineLedgerService fineLedgerService;

    @MockBean
    private LibrarySettingsService librarySettingsService;

    @Test
    void anonymousUsersCannotAccessMemberAdministrationPagesOrActions() throws Exception {
        mockMvc.perform(get("/members")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/members/add")).andExpect(status().isUnauthorized());
        mockMvc.perform(post("/members/delete/7").with(csrf()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(memberService, borrowingService, fineLedgerService, librarySettingsService);
    }

    @Test
    void membersAndUnrelatedStaffCannotAccessMemberAdministrationPagesOrActions() throws Exception {
        mockMvc.perform(get("/members").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/members/add").with(user("hr").roles("HR")))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/members/delete/7")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(memberService, borrowingService, fineLedgerService, librarySettingsService);
    }

    @Test
    void administratorsAndLibrariansCanOpenMemberAdministrationPages() throws Exception {
        when(memberService.searchMembers(isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(librarySettingsService.getSettings()).thenReturn(new LibrarySettings());

        mockMvc.perform(get("/members").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("members/list"))
                .andExpect(model().attributeExists("members", "pageSize", "librarySettings"));

        mockMvc.perform(get("/members/add").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("members/add"))
                .andExpect(model().attributeExists("member"));

        verify(memberService).searchMembers(isNull(), isNull(), any(Pageable.class));
        verify(librarySettingsService).getSettings();
        verifyNoInteractions(borrowingService, fineLedgerService);
    }

    @Test
    void memberDeletionRequiresAnAuthorizedLibraryRoleAndCsrf() throws Exception {
        mockMvc.perform(post("/members/delete/7")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/members/delete/7")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/members"));

        verify(memberService).deleteMember(7L);
    }
}
