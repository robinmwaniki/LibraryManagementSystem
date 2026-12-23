package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.BookReservation;
import com.example.librarymanagementsystem.service.ReservationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReservationWebControllerTest {

    @Mock
    private ReservationService reservationService;

    @Test
    void listReservationsClampsNegativePageAndUsesTwentyRows() {
        var reservations = new PageImpl<BookReservation>(List.of());
        when(reservationService.getAllReservations(PageRequest.of(0, 20))).thenReturn(reservations);
        var model = new ExtendedModelMap();

        String view = new ReservationWebController(reservationService).listReservations(model, -4);

        assertThat(view).isEqualTo("reservations/list");
        assertThat(model.getAttribute("reservations")).isSameAs(reservations);
        verify(reservationService).getAllReservations(PageRequest.of(0, 20));
        verifyNoMoreInteractions(reservationService);
    }

    @Test
    void collectReservationReportsSuccessAndRedirectsToReservationList() {
        var attributes = new RedirectAttributesModelMap();

        String view = new ReservationWebController(reservationService)
                .collectReservation(42L, attributes);

        assertThat(view).isEqualTo("redirect:/reservations");
        assertThat(attributes.getFlashAttributes())
                .containsEntry("success", "Reservation collected and loan created.");
        verify(reservationService).collectReservation(42L);
    }

    @Test
    void collectReservationSurfacesServiceFailureAsFlashError() {
        var attributes = new RedirectAttributesModelMap();
        when(reservationService.collectReservation(42L))
                .thenThrow(new IllegalStateException("Reservation has expired."));

        String view = new ReservationWebController(reservationService)
                .collectReservation(42L, attributes);

        assertThat(view).isEqualTo("redirect:/reservations");
        assertThat(attributes.getFlashAttributes())
                .containsEntry("error", "Reservation has expired.");
        verify(reservationService).collectReservation(42L);
    }

    @Test
    void cancelReservationPassesReservationAndMemberIdsAndReportsSuccess() {
        var attributes = new RedirectAttributesModelMap();

        String view = new ReservationWebController(reservationService)
                .cancelReservation(42L, 7L, attributes);

        assertThat(view).isEqualTo("redirect:/reservations");
        assertThat(attributes.getFlashAttributes())
                .containsEntry("success", "Reservation cancelled and queue updated.");
        verify(reservationService).cancelReservation(42L, 7L);
    }

    @Test
    void cancelReservationSurfacesOwnershipOrStateFailureAsFlashError() {
        var attributes = new RedirectAttributesModelMap();
        when(reservationService.cancelReservation(42L, 7L))
                .thenThrow(new IllegalArgumentException("Reservation does not belong to this member."));

        String view = new ReservationWebController(reservationService)
                .cancelReservation(42L, 7L, attributes);

        assertThat(view).isEqualTo("redirect:/reservations");
        assertThat(attributes.getFlashAttributes())
                .containsEntry("error", "Reservation does not belong to this member.");
        verify(reservationService).cancelReservation(42L, 7L);
    }
}
