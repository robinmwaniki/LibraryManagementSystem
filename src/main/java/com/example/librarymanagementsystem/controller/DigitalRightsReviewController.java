package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.service.DigitalRightsReviewService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/digital-rights-review")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class DigitalRightsReviewController {
    private final DigitalRightsReviewService service;

    public record ReviewRequest(@NotNull DigitalTitle.RightsReviewStatus decision,
                                @Size(max=1000) String notes) {}

    @GetMapping
    public Page<DigitalTitle> queue(
            @RequestParam(defaultValue="PENDING") DigitalTitle.RightsReviewStatus status,
            @RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") int size) {
        return service.queue(status, PageRequest.of(Math.max(0, page),
                Math.min(Math.max(1, size), 100), Sort.by(Sort.Direction.ASC, "createdAt")));
    }

    @PostMapping("/{titleId}")
    public DigitalTitle review(@PathVariable Long titleId, @Valid @RequestBody ReviewRequest request,
                               Authentication authentication) {
        return service.review(titleId, request.decision(), request.notes(), authentication.getName());
    }
}
