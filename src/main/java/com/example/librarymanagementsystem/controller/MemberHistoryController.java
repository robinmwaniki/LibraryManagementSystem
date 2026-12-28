package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.FineLedgerService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Controller
@RequestMapping("/members")
@RequiredArgsConstructor
public class MemberHistoryController {
    private static final int MAX_PAGE_SIZE = 100;
    private final BorrowingService borrowingService;
    private final MemberService memberService;
    private final FineLedgerService fineLedgerService;
    private final LibrarySettingsService librarySettingsService;

    @GetMapping("/{id}/history")
    public String history(@PathVariable Long id,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Model model) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must not be after end date.");
        }
        BorrowingRecord.BorrowStatus selectedStatus = null;
        if (status != null && !status.isBlank()) {
            try { selectedStatus = BorrowingRecord.BorrowStatus.valueOf(status.toUpperCase()); }
            catch (IllegalArgumentException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported borrowing status.");
            }
        }
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 5), MAX_PAGE_SIZE);
        LocalDateTime fromInclusive = fromDate == null ? null : fromDate.atStartOfDay();
        LocalDateTime toExclusive = toDate == null ? null : toDate.plusDays(1).atStartOfDay();
        Page<BorrowingRecord> history = borrowingService.searchMemberHistory(id, selectedStatus,
                fromInclusive, toExclusive,
                PageRequest.of(safePage, safeSize,
                        Sort.by(Sort.Direction.DESC, "borrowDate").and(Sort.by(Sort.Direction.DESC, "id"))));

        model.addAttribute("member", memberService.getMemberById(id));
        model.addAttribute("history", history);
        model.addAttribute("status", status == null ? "" : status);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("pageSize", safeSize);
        model.addAttribute("outstandingBalance", fineLedgerService.outstandingForMember(id));
        model.addAttribute("librarySettings", librarySettingsService.getSettings());
        return "members/history";
    }
}
