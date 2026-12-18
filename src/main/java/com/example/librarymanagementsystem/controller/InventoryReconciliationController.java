package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.InventoryReconciliationService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/inventory/reconciliations")
@RequiredArgsConstructor
public class InventoryReconciliationController {
    private final InventoryReconciliationService reconciliationService;
    private final BookService bookService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public String list(@RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "20") int size, Model model) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(5, size), 100);
        model.addAttribute("reconciliations", reconciliationService.findAll(
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id")))));
        model.addAttribute("pageSize", safeSize);
        return "inventory/reconciliations";
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public String newForm(@RequestParam(required = false) Long bookId, Model model) {
        model.addAttribute("books", bookService.getAllBooks());
        model.addAttribute("selectedBookId", bookId);
        if (bookId != null) model.addAttribute("selectedBook", bookService.getBookById(bookId));
        return "inventory/reconciliation-form";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public String create(@RequestParam Long bookId,
                         @RequestParam int countedAvailable,
                         @RequestParam String reason,
                         @RequestParam(defaultValue = "false") boolean submitNow,
                         Authentication authentication,
                         RedirectAttributes redirectAttributes) {
        try {
            var reconciliation = reconciliationService.createDraft(
                    bookId, countedAvailable, reason, authentication.getName());
            if (submitNow) {
                reconciliationService.submit(reconciliation.getId(), authentication.getName());
                redirectAttributes.addFlashAttribute("success", "Reconciliation submitted for administrator review.");
            } else {
                redirectAttributes.addFlashAttribute("success", "Reconciliation draft saved.");
            }
            return "redirect:/inventory/reconciliations/" + reconciliation.getId();
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/inventory/reconciliations/new?bookId=" + bookId;
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("reconciliation", reconciliationService.findById(id));
        return "inventory/reconciliation-detail";
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public String submit(@PathVariable Long id, Authentication authentication,
                         RedirectAttributes redirectAttributes) {
        try {
            reconciliationService.submit(id, authentication.getName());
            redirectAttributes.addFlashAttribute("success", "Reconciliation submitted for administrator review.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/inventory/reconciliations/" + id;
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN')")
    public String approve(@PathVariable Long id, Authentication authentication,
                          RedirectAttributes redirectAttributes) {
        try {
            reconciliationService.approve(id, authentication.getName());
            redirectAttributes.addFlashAttribute("success", "Reconciliation approved and stock ledger updated.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/inventory/reconciliations/" + id;
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public String reject(@PathVariable Long id, @RequestParam String reviewComment,
                         Authentication authentication, RedirectAttributes redirectAttributes) {
        try {
            reconciliationService.reject(id, authentication.getName(), reviewComment);
            redirectAttributes.addFlashAttribute("success", "Reconciliation rejected. No stock was changed.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/inventory/reconciliations/" + id;
    }
}
