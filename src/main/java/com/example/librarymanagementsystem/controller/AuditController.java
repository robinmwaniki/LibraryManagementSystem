package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.AuditLog;
import com.example.librarymanagementsystem.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/** Administrator-only audit history search and export screen. */
@Controller
@RequestMapping("/audit")
@RequiredArgsConstructor
public class AuditController {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_EXPORT_ROWS = 10_000;
    private static final DateTimeFormatter CSV_DATE = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final AuditLogRepository auditLogRepository;

    @GetMapping
    public String history(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "") String actor,
            @RequestParam(defaultValue = "") String action,
            @RequestParam(defaultValue = "") String entityType,
            @RequestParam(defaultValue = "") String entityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Model model) {
        boolean invalidRange = invalidRange(startDate, endDate);
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(size, 5), MAX_PAGE_SIZE);
        Page<AuditLog> entries = invalidRange
                ? Page.empty(PageRequest.of(safePage, safeSize))
                : auditLogRepository.search(
                        startDate == null ? null : startDate.atStartOfDay(),
                        endDate == null ? null : endDate.plusDays(1).atStartOfDay(),
                        normalize(actor), normalize(action), normalize(entityType), normalize(entityId),
                        PageRequest.of(safePage, safeSize));
        model.addAttribute("entries", entries);
        model.addAttribute("startDate", startDate);
        model.addAttribute("endDate", endDate);
        model.addAttribute("actor", actor);
        model.addAttribute("action", action);
        model.addAttribute("entityType", entityType);
        model.addAttribute("entityId", entityId);
        model.addAttribute("pageSize", safeSize);
        model.addAttribute("invalidRange", invalidRange);
        model.addAttribute("actions", List.of("CREATE", "UPDATE", "DELETE", "STATUS_CHANGE",
                "BORROW", "RETURN", "RENEW", "FINE_PAYMENT", "FINE_ADJUSTMENT", "IMPORT"));
        model.addAttribute("entityTypes", List.of("BOOK", "MEMBER", "BORROWING", "FINE",
                "LIBRARY_USER", "BOOK_CATALOGUE_IMPORT"));
        return "audit";
    }

    @GetMapping(value = "/export.csv", produces = "text/csv")
    @ResponseBody
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "") String actor,
            @RequestParam(defaultValue = "") String action,
            @RequestParam(defaultValue = "") String entityType,
            @RequestParam(defaultValue = "") String entityId) {
        if (invalidRange(startDate, endDate)) return ResponseEntity.badRequest().build();

        Page<AuditLog> page = auditLogRepository.search(
                startDate == null ? null : startDate.atStartOfDay(),
                endDate == null ? null : endDate.plusDays(1).atStartOfDay(),
                normalize(actor), normalize(action), normalize(entityType), normalize(entityId),
                PageRequest.of(0, MAX_EXPORT_ROWS));
        StringBuilder csv = new StringBuilder(
                "Audit ID,Timestamp,Actor,Action,Entity Type,Entity ID,Before Summary,After Summary\r\n");
        for (AuditLog entry : page.getContent()) {
            csv.append(entry.getId()).append(',')
                    .append(csvValue(entry.getOccurredAt() == null ? "" : entry.getOccurredAt().format(CSV_DATE))).append(',')
                    .append(csvValue(entry.getActor())).append(',')
                    .append(csvValue(entry.getAction())).append(',')
                    .append(csvValue(entry.getEntityType())).append(',')
                    .append(csvValue(entry.getEntityId())).append(',')
                    .append(csvValue(entry.getBeforeSummary())).append(',')
                    .append(csvValue(entry.getAfterSummary())).append("\r\n");
        }

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=library-audit-history.csv")
                .header("X-Export-Total-Events", Long.toString(page.getTotalElements()))
                .header("X-Export-Truncated", Boolean.toString(page.getTotalElements() > page.getNumberOfElements()))
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private boolean invalidRange(LocalDate startDate, LocalDate endDate) {
        return startDate != null && endDate != null && startDate.isAfter(endDate);
    }

    private String normalize(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Quotes CSV fields and neutralizes spreadsheet formula initiators. */
    private String csvValue(String value) {
        if (value == null) return "\"\"";
        String safe = value;
        if (!safe.isEmpty()) {
            char first = safe.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@'
                    || first == '\\t' || first == '\\r' || first == '\\n') {
                safe = "'" + safe;
            }
        }
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }
}
