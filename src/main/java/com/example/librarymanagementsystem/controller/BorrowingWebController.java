package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.BorrowingRecord;
import com.example.librarymanagementsystem.model.Member;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.BorrowingService;
import com.example.librarymanagementsystem.service.MemberService;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/borrowings")
@RequiredArgsConstructor
public class BorrowingWebController {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "borrowDate", "borrowDate",
            "dueDate", "dueDate",
            "returnDate", "returnDate",
            "status", "status",
            "fine", "fine");

    private final BorrowingService borrowingService;
    private final BookService bookService;
    private final MemberService memberService;
    private final LibrarySettingsService librarySettingsService;

    @GetMapping
    public String listBorrowings(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) BorrowingRecord.BorrowStatus status,
            @RequestParam(defaultValue = "false") boolean overdueOnly,
            @RequestParam(required = false) Long memberId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "borrowDate") String sort,
            @RequestParam(defaultValue = "desc") String direction,
            Model model) {
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must not be after end date.");
        }

        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        String sortField = SORT_FIELDS.getOrDefault(sort, "borrowDate");
        Sort.Direction sortDirection = "asc".equalsIgnoreCase(direction)
                ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(safePage, safeSize,
                Sort.by(sortDirection, sortField).and(Sort.by(Sort.Direction.DESC, "id")));

        LocalDateTime fromInclusive = fromDate == null ? null : fromDate.atStartOfDay();
        LocalDateTime toExclusive = toDate == null ? null : toDate.plusDays(1).atStartOfDay();
        Page<BorrowingRecord> borrowings = borrowingService.searchBorrowings(
                status, overdueOnly, memberId, fromInclusive, toExclusive, pageable);

        model.addAttribute("borrowings", borrowings);
        model.addAttribute("librarySettings", librarySettingsService.getSettings());
        model.addAttribute("overdueCount", borrowingService.countOverdueBorrowings());
        model.addAttribute("status", status);
        model.addAttribute("overdueOnly", overdueOnly);
        model.addAttribute("memberId", memberId);
        model.addAttribute("fromDate", fromDate);
        model.addAttribute("toDate", toDate);
        model.addAttribute("pageSize", safeSize);
        model.addAttribute("sort", sortField);
        model.addAttribute("direction", sortDirection.name().toLowerCase());
        return "borrowings/list";
    }

    @GetMapping("/borrow")
    public String showBorrowForm(Model model) {
        populateBorrowForm(model);
        return "borrowings/borrow";
    }

    @PostMapping("/borrow")
    public String borrowBook(@RequestParam Long bookId,
                              @RequestParam Long memberId,
                              Model model) {
        try {
            borrowingService.borrowBook(bookId, memberId);
        } catch (RuntimeException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("bookId", bookId);
            model.addAttribute("memberId", memberId);
            populateBorrowForm(model);
            return "borrowings/borrow";
        }
        return "redirect:/borrowings";
    }

    private void populateBorrowForm(Model model) {
        model.addAttribute("availableBooks", bookService.getAvailableBooks());
        model.addAttribute("activeMembers", memberService.getAllMembers().stream()
                .filter(m -> m.getStatus() == Member.MembershipStatus.ACTIVE)
                .toList());
        model.addAttribute("settings", librarySettingsService.getSettings());
    }

    @GetMapping("/return")
    public String showReturnForm(@RequestParam(required = false) Long memberId, Model model) {
        model.addAttribute("members", memberService.getAllMembers());
        model.addAttribute("selectedMemberId", memberId);
        model.addAttribute("librarySettings", librarySettingsService.getSettings());

        if (memberId != null) {
            Member member = memberService.getMemberById(memberId);
            List<BorrowingRecord> activeBorrowings = borrowingService.getActiveBorrowingsByMember(memberId);
            long overdueCount = activeBorrowings.stream()
                    .filter(b -> b.getDueDate() != null && b.getDueDate().isBefore(LocalDateTime.now()))
                    .count();

            model.addAttribute("memberName", member.getFirstName() + " " + member.getLastName());
            model.addAttribute("activeBorrowings", activeBorrowings);
            model.addAttribute("overdueCount", overdueCount);
        } else {
            model.addAttribute("activeBorrowings", Collections.emptyList());
        }
        return "borrowings/return";
    }

    @PostMapping("/renew/{id}")
    public String renewBook(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            borrowingService.renewBook(id);
            redirectAttributes.addFlashAttribute("success", "Loan renewed successfully.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/borrowings";
    }

    @PostMapping("/return/{id}")
    public String returnBook(@PathVariable Long id, @RequestParam(required = false) Long memberId) {
        borrowingService.returnBook(id);
        String redirect = "redirect:/borrowings/return";
        if (memberId != null) {
            redirect += "?memberId=" + memberId;
        }
        return redirect;
    }

    @GetMapping("/member/{id}")
    public String borrowingHistoryForMember(@PathVariable Long id) {
        return "redirect:/borrowings?memberId=" + id;
    }
}
