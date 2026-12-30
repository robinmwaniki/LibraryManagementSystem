package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.DigitalLoan;
import com.example.librarymanagementsystem.service.DigitalLoanService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalLoanWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalLoanWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private DigitalLoanService loans;

    @Test
    void anonymousUsersCannotViewOrReturnDigitalLoans() throws Exception {
        mockMvc.perform(get("/member/digital-loans"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/member/digital-loans/17/return").with(csrf()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(loans);
    }

    @Test
    void nonMembersCannotViewOrReturnDigitalLoans() throws Exception {
        for (var identity : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                user("admin").roles("ADMIN"),
                user("librarian").roles("LIBRARIAN"),
                user("hr").roles("HR")
        }) {
            mockMvc.perform(get("/member/digital-loans").with(identity))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/member/digital-loans/17/return")
                            .with(identity).with(csrf()))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(loans);
    }

    @Test
    void digitalReadersCanUseTheirOwnDigitalLoanPage() throws Exception {
        when(loans.listActive("digital-reader")).thenReturn(List.of());
        mockMvc.perform(get("/reader/digital-loans").with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-loans"))
                .andExpect(model().attribute("loans", List.of()));
        when(loans.returnLoan("digital-reader", 17L)).thenReturn(new DigitalLoan());
        mockMvc.perform(post("/reader/digital-loans/17/return")
                        .with(user("digital-reader").roles("DIGITAL_READER")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/reader/digital-loans"));
        verify(loans).listActive("digital-reader");
        verify(loans).returnLoan("digital-reader", 17L);
    }

    @Test
    void authenticatedMembersCanViewAndReturnTheirDigitalLoans() throws Exception {
        when(loans.listActive("reader")).thenReturn(List.of());

        mockMvc.perform(get("/member/digital-loans")
                        .with(user("reader").roles("MEMBER")))
                .andExpect(status().isOk())
                .andExpect(view().name("member/digital-loans"))
                .andExpect(model().attribute("loans", List.of()));

        when(loans.returnLoan("reader", 17L)).thenReturn(new DigitalLoan());
        mockMvc.perform(post("/member/digital-loans/17/return")
                        .with(user("reader").roles("MEMBER")).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/member/digital-loans"));

        verify(loans).listActive("reader");
        verify(loans).returnLoan("reader", 17L);
        verifyNoMoreInteractions(loans);
    }
}
