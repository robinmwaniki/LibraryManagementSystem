package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.AcquisitionFund;
import com.example.librarymanagementsystem.model.AcquisitionOrder;
import com.example.librarymanagementsystem.model.AcquisitionSupplier;
import com.example.librarymanagementsystem.service.AcquisitionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(AcquisitionController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class AcquisitionControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AcquisitionService acquisitionService;

    private static final String SUPPLIER_JSON = """
            {"name":"Example Supplier"}
            """;
    private static final String FUND_JSON = """
            {"code":"GEN","name":"General","allocatedAmount":1000.00,"currency":"KES"}
            """;
    private static final String ORDER_JSON = """
            {"orderNumber":"PO-2026-001","supplierId":1,"fundId":1,"lines":[]}
            """;

    @Test
    void anonymousMembersAndHrUsersCannotCreateSuppliers() throws Exception {
        mockMvc.perform(post("/api/acquisitions/suppliers")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUPPLIER_JSON))
                .andExpect(status().isUnauthorized());

        assertForbiddenForRole("member", "MEMBER", "/api/acquisitions/suppliers", SUPPLIER_JSON);
        assertForbiddenForRole("hr", "HR", "/api/acquisitions/suppliers", SUPPLIER_JSON);

        verifyNoInteractions(acquisitionService);
    }

    @Test
    void anonymousUsersCannotCreateFundsOrdersApproveOrReceive() throws Exception {
        assertAnonymousUnauthorized("/api/acquisitions/funds", FUND_JSON);
        assertAnonymousUnauthorized("/api/acquisitions/orders", ORDER_JSON);
        assertAnonymousUnauthorized("/api/acquisitions/orders/1/approve", null);
        assertAnonymousUnauthorized("/api/acquisitions/orders/1/lines/1/receive?quantity=1", null);

        verifyNoInteractions(acquisitionService);
    }

    @Test
    void membersAndHrUsersCannotCreateFundsOrdersApproveOrReceive() throws Exception {
        for (String[] role : new String[][]{{"member", "MEMBER"}, {"hr", "HR"}}) {
            assertForbiddenForRole(role[0], role[1], "/api/acquisitions/funds", FUND_JSON);
            assertForbiddenForRole(role[0], role[1], "/api/acquisitions/orders", ORDER_JSON);
            assertForbiddenForRole(role[0], role[1], "/api/acquisitions/orders/1/approve", null);
            assertForbiddenForRole(role[0], role[1],
                    "/api/acquisitions/orders/1/lines/1/receive?quantity=1", null);
        }

        verifyNoInteractions(acquisitionService);
    }

    @Test
    void administratorsAndLibrariansCanCreateSuppliers() throws Exception {
        when(acquisitionService.createSupplier(any(AcquisitionService.SupplierRequest.class)))
                .thenReturn(new AcquisitionSupplier());

        mockMvc.perform(post("/api/acquisitions/suppliers")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUPPLIER_JSON))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/acquisitions/suppliers")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUPPLIER_JSON))
                .andExpect(status().isCreated());

        verify(acquisitionService, times(2))
                .createSupplier(any(AcquisitionService.SupplierRequest.class));
        verifyNoMoreInteractions(acquisitionService);
    }

    @Test
    void administratorsAndLibrariansCanCreateFundsOrdersApproveAndReceive() throws Exception {
        when(acquisitionService.createFund(any(AcquisitionService.FundRequest.class)))
                .thenReturn(new AcquisitionFund());
        when(acquisitionService.createOrder(any(AcquisitionService.OrderRequest.class), anyString()))
                .thenReturn(new AcquisitionOrder());
        when(acquisitionService.approveOrder(eq(1L), anyString())).thenReturn(new AcquisitionOrder());
        when(acquisitionService.receiveLine(eq(1L), eq(1L), eq(1), anyString()))
                .thenReturn(new AcquisitionOrder());

        for (String[] role : new String[][]{{"admin", "ADMIN"}, {"librarian", "LIBRARIAN"}}) {
            RequestPostProcessor identity = user(role[0]).roles(role[1]);

            mockMvc.perform(post("/api/acquisitions/funds")
                            .with(identity).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(FUND_JSON))
                    .andExpect(status().isCreated());

            mockMvc.perform(post("/api/acquisitions/orders")
                            .with(identity).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(ORDER_JSON))
                    .andExpect(status().isCreated());

            mockMvc.perform(post("/api/acquisitions/orders/1/approve")
                            .with(identity).with(csrf()))
                    .andExpect(status().isOk());

            mockMvc.perform(post("/api/acquisitions/orders/1/lines/1/receive?quantity=1")
                            .with(identity).with(csrf()))
                    .andExpect(status().isOk());
        }

        verify(acquisitionService, times(2)).createFund(any(AcquisitionService.FundRequest.class));
        verify(acquisitionService, times(2)).createOrder(any(AcquisitionService.OrderRequest.class), anyString());
        verify(acquisitionService, times(2)).approveOrder(eq(1L), anyString());
        verify(acquisitionService, times(2)).receiveLine(eq(1L), eq(1L), eq(1), anyString());
        verifyNoMoreInteractions(acquisitionService);
    }

    private void assertAnonymousUnauthorized(String path, String body) throws Exception {
        var request = post(path).with(csrf()).contentType(MediaType.APPLICATION_JSON);
        if (body != null) request.content(body);
        mockMvc.perform(request).andExpect(status().isUnauthorized());
    }

    private void assertForbiddenForRole(String username, String role, String path, String body)
            throws Exception {
        var request = post(path).with(user(username).roles(role)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON);
        if (body != null) request.content(body);
        mockMvc.perform(request).andExpect(status().isForbidden());
    }
}
