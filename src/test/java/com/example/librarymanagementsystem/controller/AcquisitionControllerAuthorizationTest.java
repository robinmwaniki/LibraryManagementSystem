package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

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

    @Test
    void anonymousMembersAndHrUsersCannotCreateSuppliers() throws Exception {
        mockMvc.perform(post("/api/acquisitions/suppliers")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUPPLIER_JSON))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/acquisitions/suppliers")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUPPLIER_JSON))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/acquisitions/suppliers")
                        .with(user("hr").roles("HR"))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(SUPPLIER_JSON))
                .andExpect(status().isForbidden());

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
}
