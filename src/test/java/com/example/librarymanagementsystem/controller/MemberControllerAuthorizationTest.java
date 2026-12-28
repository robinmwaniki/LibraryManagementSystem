package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.service.MemberService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MemberController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class MemberControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MemberService memberService;

    @Test
    void anonymousMembersAndHrUsersCannotListOrReadMemberRecords() throws Exception {
        assertUnauthorized("/api/members");
        assertUnauthorized("/api/members/1");
        assertUnauthorized("/api/members/search?lastName=Otieno");

        for (String[] role : new String[][]{{"member", "MEMBER"}, {"hr", "HR"}}) {
            assertForbidden(role[0], role[1], "/api/members");
            assertForbidden(role[0], role[1], "/api/members/1");
            assertForbidden(role[0], role[1], "/api/members/search?lastName=Otieno");
        }

        verifyNoInteractions(memberService);
    }

    @Test
    void administratorsAndLibrariansCanListAndReadMemberRecords() throws Exception {
        when(memberService.searchMembers(anyString(), isNull(), any()))
                .thenReturn(Page.empty());
        when(memberService.getMemberById(1L)).thenReturn(new Member());
        when(memberService.searchMembersByName("Otieno")).thenReturn(List.of());

        for (String[] role : new String[][]{{"admin", "ADMIN"}, {"librarian", "LIBRARIAN"}}) {
            RequestPostProcessor identity = user(role[0]).roles(role[1]);
            mockMvc.perform(get("/api/members").with(identity))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/members/1").with(identity))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/members/search?lastName=Otieno").with(identity))
                    .andExpect(status().isOk());
        }

        verify(memberService, times(2)).searchMembers(eq(""), isNull(), any());
        verify(memberService, times(2)).getMemberById(1L);
        verify(memberService, times(2)).searchMembersByName("Otieno");
        verifyNoMoreInteractions(memberService);
    }

    private void assertUnauthorized(String path) throws Exception {
        mockMvc.perform(get(path).with(csrf()).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }

    private void assertForbidden(String username, String role, String path) throws Exception {
        mockMvc.perform(get(path).with(user(username).roles(role)).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
    }
}