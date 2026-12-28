package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.exception.ResourceNotFoundException;
import com.example.librarymanagementsystem.model.FinePayment;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import com.example.librarymanagementsystem.repository.FinePaymentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import java.util.Locale;

@Controller
@RequestMapping("/fines/payments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class FineReceiptWebController {
    private final FinePaymentRepository paymentRepository;
    private final LibrarySettingsService librarySettingsService;

    @GetMapping("/{paymentId}/receipt")
    public String receipt(@PathVariable Long paymentId, Model model) {
        FinePayment payment = paymentRepository.findReceiptById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Fine payment receipt not found."));
        int year = payment.getPaidAt().getYear();
        String receiptNumber = "FINE-" + year + "-" + String.format(Locale.ROOT, "%08d", payment.getId());
        model.addAttribute("payment", payment);
        model.addAttribute("receiptNumber", receiptNumber);
        model.addAttribute("librarySettings", librarySettingsService.getSettings());
        return "fines/receipt";
    }
}
