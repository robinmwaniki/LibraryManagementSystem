package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.BookReservation;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
    void administratorsAndLibrariansCanInvokeEveryReservationEndpoint() throws Exception {
        BookReservation reservation = new BookReservation();
        when(reservationService.reserveBook(8L, 17L)).thenReturn(reservation);
        when(reservationService.collectReservation(41L)).thenReturn(reservation);
        when(reservationService.cancelReservation(41L, 17L)).thenReturn(reservation);
        when(reservationService.getMemberReservations(17L)).thenReturn(List.of());
        when(reservationService.getBookQueue(8L)).thenReturn(List.of());

        for (String[] identity : List.of(new String[]{"admin", "ADMIN"}, new String[]{"librarian", "LIBRARIAN"})) {
            var principal = user(identity[0]).roles(identity[1]);
            mockMvc.perform(post("/api/reservations").param("bookId", "8").param("memberId", "17")
                            .with(principal).with(csrf()))
                    .andExpect(status().isCreated());
            mockMvc.perform(post("/api/reservations/41/collect").with(principal).with(csrf()))
                    .andExpect(status().isOk());
            mockMvc.perform(delete("/api/reservations/41").param("memberId", "17")
                            .with(principal).with(csrf()))
                    .andExpect(status().isOk());
            mockMvc.perform(get("/api/reservations/member/17").with(principal))
                    .andExpect(status().isOk()).andExpect(content().json("[]"));
            mockMvc.perform(get("/api/reservations/book/8/queue").with(principal))
                    .andExpect(status().isOk()).andExpect(content().json("[]"));
        }

        verify(reservationService, times(2)).reserveBook(8L, 17L);
        verify(reservationService, times(2)).collectReservation(41L);
        verify(reservationService, times(2)).cancelReservation(41L, 17L);
        verify(reservationService, times(2)).getMemberReservations(17L);
        verify(reservationService, times(2)).getBookQueue(8L);
        verifyNoMoreInteractions(reservationService);
    }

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
    void anonymousMembersAndHrUsersCannotMutateReservationsOrReadBookQueues() throws Exception {
        mockMvc.perform(post("/api/reservations").param("bookId", "8").param("memberId", "17").with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/reservations/41/collect").with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete("/api/reservations/41").param("memberId", "17").with(csrf()))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reservations/book/8/queue"))
                .andExpect(status().isUnauthorized());

        for (var identity : List.of(user("member").roles("MEMBER"), user("hr").roles("HR"))) {
            mockMvc.perform(post("/api/reservations").param("bookId", "8").param("memberId", "17")
                            .with(identity).with(csrf()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/reservations/41/collect").with(identity).with(csrf()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(delete("/api/reservations/41").param("memberId", "17")
                            .with(identity).with(csrf()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(get("/api/reservations/book/8/queue").with(identity))
                    .andExpect(status().isForbidden());
        }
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
