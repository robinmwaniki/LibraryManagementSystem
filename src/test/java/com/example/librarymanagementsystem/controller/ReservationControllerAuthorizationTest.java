package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.ReservationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ReservationController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class ReservationControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ReservationService reservationService;

    @Test
    void anonymousMembersAndOtherStaffRolesCannotReadReservationMemberEndpoint() throws Exception {
        mockMvc.perform(get("/api/reservations/member/42"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/reservations/member/42")
                        .with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/reservations/member/42")
                        .with(user("hr").roles("HR")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(reservationService);
    }

    @Test
    void administratorsAndLibrariansCanReadReservationMemberEndpoint() throws Exception {
        when(reservationService.getMemberReservations(42L)).thenReturn(List.of());

        mockMvc.perform(get("/api/reservations/member/42")
                        .with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        mockMvc.perform(get("/api/reservations/member/42")
                        .with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(reservationService, times(2)).getMemberReservations(42L);
        verifyNoMoreInteractions(reservationService);
    }
}
