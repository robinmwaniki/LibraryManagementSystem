package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.InventoryMovement;
import com.example.librarymanagementsystem.service.BookService;
import com.example.librarymanagementsystem.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;

@Controller
@RequestMapping("/books")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class InventoryWebController {
    private final BookService bookService;
    private final InventoryService inventoryService;

    @GetMapping("/{bookId}/inventory")
    public String history(@PathVariable Long bookId,
                          @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "20") int size,
                          Model model) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(5, size), 100);
        model.addAttribute("book", bookService.getBookById(bookId));
        model.addAttribute("movements", inventoryService.getMovementHistory(bookId,
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "occurredAt")
                        .and(Sort.by(Sort.Direction.DESC, "id")))));
        model.addAttribute("reasons", Arrays.asList(InventoryMovement.Reason.values()));
        model.addAttribute("pageSize", safeSize);
        return "books/inventory";
    }

    @PostMapping("/{bookId}/inventory")
    public String adjust(@PathVariable Long bookId,
                         @RequestParam int quantityDelta,
                         @RequestParam InventoryMovement.Reason reason,
                         @RequestParam(required = false) String reference,
                         Authentication authentication,
                         RedirectAttributes redirectAttributes) {
        try {
            inventoryService.adjustStock(bookId, quantityDelta, reason,
                    authentication.getName(), reference);
            redirectAttributes.addFlashAttribute("success", "Inventory movement recorded successfully.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/books/" + bookId + "/inventory";
    }
}
