package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.service.DigitalRightsReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/digital-library/rights-review")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class DigitalRightsReviewWebController {
    private final DigitalRightsReviewService reviews;

    @GetMapping
    public String queue(Model model) {
        model.addAttribute("titles", reviews.queue(DigitalTitle.RightsReviewStatus.PENDING,
                PageRequest.of(0, 100, Sort.by(Sort.Direction.ASC, "createdAt"))));
        return "admin/digital-rights-review";
    }

    @PostMapping("/{titleId}")
    public String review(@PathVariable Long titleId,
                         @RequestParam DigitalTitle.RightsReviewStatus decision,
                         @RequestParam(required=false) String notes,
                         Authentication authentication) {
        reviews.review(titleId, decision, notes, authentication.getName());
        return "redirect:/digital-library/rights-review";
    }
}
