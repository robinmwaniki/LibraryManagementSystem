package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.DigitalLoanService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('MEMBER', 'DIGITAL_READER')")
public class DigitalLoanWebController {
    private final DigitalLoanService loans;

    @GetMapping({"/member/digital-loans", "/reader/digital-loans"})
    public String myLoans(Authentication authentication, Model model) {
        model.addAttribute("loans", loans.listActive(authentication.getName()));
        boolean digitalReader = authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_DIGITAL_READER"));
        return digitalReader ? "reader/digital-loans" : "member/digital-loans";
    }

    @PostMapping({"/member/digital-loans/{loanId}/return", "/reader/digital-loans/{loanId}/return"})
    public String returnLoan(@PathVariable Long loanId, Authentication authentication,
                             RedirectAttributes redirect) {
        try {
            loans.returnLoan(authentication.getName(), loanId);
            redirect.addFlashAttribute("success", "Digital title returned. Its reading place is now available.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_DIGITAL_READER"))
                ? "redirect:/reader/digital-loans" : "redirect:/member/digital-loans";
    }
}
