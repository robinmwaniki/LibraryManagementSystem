package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.catalogue.ExternalBookDiscoveryService;
import com.example.librarymanagementsystem.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.TestPropertySource;

import java.util.List;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(ExternalBookDiscoveryController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class ExternalBookDiscoveryControllerAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ExternalBookDiscoveryService discovery;

    @Test
    void anonymousUsersCannotSearchExternalCatalogue() throws Exception {
        mockMvc.perform(get("/api/digital-library/discovery").param("query", "dune"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(discovery);
    }

    @Test
    void membersCanSearchExternalCatalogue() throws Exception {
        when(discovery.search("dune", 8)).thenReturn(
                new ExternalBookDiscoveryService.DiscoveryResult("dune", List.of(), List.of()));

        mockMvc.perform(get("/api/digital-library/discovery").param("query", "dune")
                        .with(user("member").roles("MEMBER")))
                .andExpect(status().isOk());

        verify(discovery).search("dune", 8);
    }

    @Test
    void librariansCanSearchExternalCatalogue() throws Exception {
        when(discovery.search("dune", 8)).thenReturn(
                new ExternalBookDiscoveryService.DiscoveryResult("dune", List.of(), List.of()));

        mockMvc.perform(get("/api/digital-library/discovery").param("query", "dune")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk());

        verify(discovery).search("dune", 8);
    }

    @Test
    void administratorsCanSearchExternalCatalogue() throws Exception {
        when(discovery.search("dune", 8)).thenReturn(
                new ExternalBookDiscoveryService.DiscoveryResult("dune", List.of(), List.of()));

        mockMvc.perform(get("/api/digital-library/discovery").param("query", "dune")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());

        verify(discovery).search("dune", 8);
    }
}
