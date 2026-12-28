package com.example.librarymanagementsystem;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.repository.MemberRepository;
import com.example.librarymanagementsystem.service.LibraryUserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression coverage for member access to staff-only operational APIs.
 * The member portal remains the supported member-facing workflow.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OperationalApiAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @Autowired private LibraryUserService users;
    @Autowired private MemberRepository members;

    @Test
    void memberCannotAccessStaffOperationalApisByGuessingResourceIds() throws Exception {
        String suffix = java.util.UUID.randomUUID().toString().substring(0, 8);
        Member member = new Member();
        member.setFirstName("API");
        member.setLastName("Authorization");
        member.setEmail("api.authorization." + suffix + "@example.test");
        member.setPhone("+254700000301");
        member = members.saveAndFlush(member);

        String username = "api-member-" + suffix;
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("test-admin", "test-password", "ROLE_ADMIN"));
        try {
            users.createMemberAccount(member.getId(), username,
                    "api-member-password-123", "test-admin");
        } finally {
            SecurityContextHolder.clearContext();
        }

        var memberAuth = SecurityMockMvcRequestPostProcessors.httpBasic(
                username, "api-member-password-123");

        mockMvc.perform(get("/api/reservations/member/" + member.getId())
                        .with(memberAuth).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/serials/subscriptions/1/issues")
                        .with(memberAuth).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/acquisitions/orders")
                        .with(memberAuth).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/fines/1/balance")
                        .with(memberAuth).accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/books/marcxml/export")
                        .with(memberAuth).accept(MediaType.APPLICATION_XML))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/borrowings").with(memberAuth)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/borrowings/overdue").with(memberAuth)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/borrowings/member/" + member.getId()).with(memberAuth)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/borrowings/member/" + member.getId() + "/active").with(memberAuth)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/borrowings/1").with(memberAuth)
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isForbidden());
        mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/api/borrowings/borrow").param("bookId", "1")
                        .param("memberId", member.getId().toString()).with(memberAuth)
                        .with(SecurityMockMvcRequestPostProcessors.csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousVisitorsCannotAccessStaffOperationalApis() throws Exception {
        mockMvc.perform(get("/api/reservations/member/1")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/serials/subscriptions/1/issues")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/acquisitions/orders")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/fines/1/balance")
                        .accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/books/marcxml/export")
                        .accept(MediaType.APPLICATION_XML))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/borrowings").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/borrowings/overdue").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/borrowings/member/1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/borrowings/member/1/active").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/borrowings/1").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnauthorized());
    }
}
