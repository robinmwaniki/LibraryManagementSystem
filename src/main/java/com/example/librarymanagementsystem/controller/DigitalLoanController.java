package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.DigitalLoan;
import com.example.librarymanagementsystem.service.DigitalLoanService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

@RestController
@RequestMapping("/api/digital-loans")
@PreAuthorize("hasRole('MEMBER')")
@RequiredArgsConstructor
public class DigitalLoanController {
    private final DigitalLoanService loans;

    public record LoanResponse(Long id, Long titleId, String title, LocalDateTime borrowedAt,
                               LocalDateTime dueAt, DigitalLoan.Status status) {
        static LoanResponse from(DigitalLoan loan) {
            return new LoanResponse(loan.getId(), loan.getDigitalTitle().getId(),
                    loan.getDigitalTitle().getTitle(), loan.getBorrowedAt(), loan.getDueAt(), loan.getStatus());
        }
    }

    @GetMapping("/mine")
    public List<LoanResponse> mine(Authentication authentication) {
        return loans.listActive(authentication.getName()).stream().map(LoanResponse::from).toList();
    }

    @PostMapping("/{titleId}")
    @ResponseStatus(HttpStatus.CREATED)
    public LoanResponse borrow(@PathVariable Long titleId, Authentication authentication) {
        return LoanResponse.from(loans.borrow(authentication.getName(), titleId));
    }

    @PostMapping("/{loanId}/return")
    public LoanResponse returnLoan(@PathVariable Long loanId, Authentication authentication) {
        return LoanResponse.from(loans.returnLoan(authentication.getName(), loanId));
    }
}
