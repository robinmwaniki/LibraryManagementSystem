package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.FineAdjustment;
import com.example.librarymanagementsystem.model.FinePayment;
import com.example.librarymanagementsystem.service.FineLedgerService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(FineLedgerController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class FineLedgerControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private FineLedgerService fineLedgerService;

    @Test
    void onlyAdministratorsCanReadFineBalancesAndLedgerHistory() throws Exception {
        List<String> paths = List.of(
                "/api/fines/41/balance",
                "/api/fines/41/payments",
                "/api/fines/41/adjustments",
                "/api/fines/members/17/balance"
        );

        for (String path : paths) {
            mockMvc.perform(get(path).with(user("librarian").roles("LIBRARIAN")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path).with(user("member").roles("MEMBER")))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized());
        }

        verifyNoInteractions(fineLedgerService);
    }

    @Test
    void onlyAdministratorsCanRecordPaymentsAndAdjustments() throws Exception {
        mockMvc.perform(post("/api/fines/41/payments")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"5.00\",\"reference\":\"RCPT-41\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/fines/41/payments")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"5.00\",\"reference\":\"RCPT-41\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/fines/41/adjustments")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"-2.00\",\"reason\":\"Approved correction\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/fines/41/adjustments")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"-2.00\",\"reason\":\"Approved correction\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(fineLedgerService);
    }

    @Test
    void administratorCanUseFineLedgerEndpointsAndActorIsPassedToMutations() throws Exception {
        when(fineLedgerService.outstandingForLoan(41L)).thenReturn(new BigDecimal("12.50"));
        when(fineLedgerService.outstandingForMember(17L)).thenReturn(new BigDecimal("12.50"));
        when(fineLedgerService.paymentHistory(41L)).thenReturn(List.of());
        when(fineLedgerService.adjustmentHistory(41L)).thenReturn(List.of());
        when(fineLedgerService.recordPayment(eq(41L), any(), any(), eq("admin")))
                .thenReturn(new FinePayment());
        when(fineLedgerService.adjustFine(eq(41L), any(), any(), eq("admin")))
                .thenReturn(new FineAdjustment());

        var admin = user("admin").roles("ADMIN");
        mockMvc.perform(get("/api/fines/41/balance").with(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/api/fines/41/payments").with(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/api/fines/41/adjustments").with(admin)).andExpect(status().isOk());
        mockMvc.perform(get("/api/fines/members/17/balance").with(admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/fines/41/payments")
                        .with(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"5.00\",\"reference\":\"RCPT-41\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/fines/41/adjustments")
                        .with(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":\"-2.00\",\"reason\":\"Approved correction\"}"))
                .andExpect(status().isOk());

        verify(fineLedgerService).recordPayment(eq(41L), eq(new BigDecimal("5.00")), eq("RCPT-41"), eq("admin"));
        verify(fineLedgerService).adjustFine(eq(41L), eq(new BigDecimal("-2.00")), eq("Approved correction"), eq("admin"));
    }
}
