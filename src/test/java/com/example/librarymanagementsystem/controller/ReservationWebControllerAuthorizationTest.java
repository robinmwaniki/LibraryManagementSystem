package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.ReservationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReservationWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class ReservationWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ReservationService reservationService;

    @Test
    void administratorsAndLibrariansCanViewReservationQueue() throws Exception {
        when(reservationService.getAllReservations(any(Pageable.class))).thenReturn(Page.empty());
        mockMvc.perform(get("/reservations").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("reservations/list"));

        mockMvc.perform(get("/reservations").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(view().name("reservations/list"));

        verify(reservationService, times(2)).getAllReservations(any());
    }

    @Test
    void membersAndUnrelatedStaffCannotViewReservationQueue() throws Exception {
        mockMvc.perform(get("/reservations").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/reservations").with(user("employee").roles("EMPLOYEE")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/reservations"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(reservationService);
    }

    @Test
    void onlyAuthorizedLibraryStaffCanCollectReservations() throws Exception {
        mockMvc.perform(post("/reservations/42/collect")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/reservations/42/collect")
                        .with(user("librarian").roles("LIBRARIAN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/reservations"));

        verify(reservationService, times(1)).collectReservation(42L);
    }

    @Test
    void onlyAuthorizedLibraryStaffCanCancelReservations() throws Exception {
        mockMvc.perform(post("/reservations/42/cancel")
                        .param("memberId", "7")
                        .with(user("member").roles("MEMBER"))
                        .with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/reservations/42/cancel")
                        .param("memberId", "7")
                        .with(user("admin").roles("ADMIN"))
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/reservations"));

        verify(reservationService, times(1)).cancelReservation(42L, 7L);
    }

    @Test
    void stateChangingReservationRouteRequiresCsrfToken() throws Exception {
        mockMvc.perform(post("/reservations/42/collect")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(reservationService);
    }
}
