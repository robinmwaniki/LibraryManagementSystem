package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.DigitalLoan;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.service.DigitalLoanService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(DigitalLoanController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class DigitalLoanControllerAuthorizationTest {
    @Autowired private MockMvc mockMvc;
    @MockBean private DigitalLoanService loans;

    @Test
    void onlyMembersCanViewTheirDigitalLoans() throws Exception {
        mockMvc.perform(get("/api/digital-loans/mine")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/digital-loans/mine").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
        when(loans.listActive("reader")).thenReturn(List.of());
        mockMvc.perform(get("/api/digital-loans/mine").with(user("reader").roles("MEMBER")))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(loans).listActive("reader");
    }

    @Test
    void digitalReaderCanViewDigitalLoans() throws Exception {
        when(loans.listActive("digital-reader")).thenReturn(List.of());
        mockMvc.perform(get("/api/digital-loans/mine").with(user("digital-reader").roles("DIGITAL_READER")))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(loans).listActive("digital-reader");
    }

    @Test
    void memberCanBorrowAndReturnOnlyThroughAuthenticatedEndpoints() throws Exception {
        DigitalTitle title = new DigitalTitle(); title.setId(12L);
        Member member = new Member(); member.setId(8L);
        DigitalLoan loan = new DigitalLoan(); loan.setId(55L); loan.setDigitalTitle(title);
        loan.setMember(member); loan.setStatus(DigitalLoan.Status.ACTIVE);
        loan.setBorrowedAt(LocalDateTime.now()); loan.setDueAt(LocalDateTime.now().plusDays(14));
        when(loans.borrow("reader", 12L)).thenReturn(loan);
        when(loans.returnLoan("reader", 55L)).thenReturn(loan);
        mockMvc.perform(post("/api/digital-loans/12").with(user("reader").roles("MEMBER")).with(csrf()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.titleId").value(12));
        mockMvc.perform(post("/api/digital-loans/55/return").with(user("reader").roles("MEMBER")).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(55));
        verify(loans).borrow("reader", 12L);
        verify(loans).returnLoan("reader", 55L);
    }
}
