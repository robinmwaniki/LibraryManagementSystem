package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.AuditLog;
import com.example.librarymanagementsystem.repository.AuditLogRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Pageable;
import java.time.LocalDateTime;
import org.springframework.ui.ExtendedModelMap;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuditControllerTest {
    @Test
    void searchUsesInclusiveEndDateAndAllProvidedFilters() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        Page<AuditLog> page = new PageImpl<>(List.of(), PageRequest.of(0, 20), 0);
        when(repository.search(any(), any(), any(), any(), any(), any(), any())).thenReturn(page);
        AuditController controller = new AuditController(repository);

        controller.history(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                "admin", "UPDATE", "BOOK", "12", 0, 20, new ExtendedModelMap());

        verify(repository).search(
                eq(LocalDate.of(2026, 11, 1).atStartOfDay()),
                eq(LocalDate.of(2026, 12, 1).atStartOfDay()),
                eq("admin"), eq("UPDATE"), eq("BOOK"), eq("12"), eq(PageRequest.of(0, 20)));
    }


    @Test
    void exportsFilteredAuditEventsAndNeutralizesSpreadsheetFormulas() {
        AuditLog entry = new AuditLog();
        entry.setId(9L);
        entry.setOccurredAt(LocalDateTime.of(2026, 11, 15, 10, 30));
        entry.setActor("=HYPERLINK(\\"https://bad.example\\")");
        entry.setAction("UPDATE");
        entry.setEntityType("BOOK");
        entry.setEntityId("7");
        entry.setBeforeSummary("+SUM(A1:A2)");
        entry.setAfterSummary("title changed, \\"quoted\\"");
        AuditLogRepository repository = mock(AuditLogRepository.class);
        when(repository.search(any(), any(), any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(entry), PageRequest.of(0, 10_000), 10_001));
        AuditController controller = new AuditController(repository);

        var response = controller.export(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30),
                "admin", "UPDATE", "BOOK", "7");

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("true", response.getHeaders().getFirst("X-Export-Truncated"));
        assertEquals("10001", response.getHeaders().getFirst("X-Export-Total-Events"));
        String csv = new String(response.getBody(), java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(csv.contains("\\"'=HYPERLINK(\\"\\"https://bad.example\\"\\")\\""));
        assertTrue(csv.contains("\\"'+SUM(A1:A2)\\""));
        assertTrue(csv.contains("title changed, \\"\\"quoted\\"\\""));
        verify(repository).search(eq(LocalDate.of(2026, 11, 1).atStartOfDay()),
                eq(LocalDate.of(2026, 12, 1).atStartOfDay()), eq("admin"),
                eq("UPDATE"), eq("BOOK"), eq("7"), eq(PageRequest.of(0, 10_000)));
    }

    @Test
    void invalidAuditExportDateRangeReturnsBadRequestWithoutQuery() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        AuditController controller = new AuditController(repository);

        var response = controller.export(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1),
                "", "", "", "");

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verifyNoInteractions(repository);
    }

    @Test
    void invalidDateRangeReturnsEmptyPageWithoutQuery() {
        AuditLogRepository repository = mock(AuditLogRepository.class);
        AuditController controller = new AuditController(repository);
        ExtendedModelMap model = new ExtendedModelMap();

        controller.history(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 11, 1),
                "", "", "", "", -2, 500, model);

        verifyNoInteractions(repository);
        assertEquals(true, model.get("invalidRange"));
        assertEquals(100, model.get("pageSize"));
        assertEquals(0L, ((Page<?>) model.get("entries")).getTotalElements());
    }
}