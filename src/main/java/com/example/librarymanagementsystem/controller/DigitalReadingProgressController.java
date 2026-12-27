package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.DigitalReadingProgressService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/digital-titles/{titleId}/progress")
@PreAuthorize("hasRole('MEMBER')")
@RequiredArgsConstructor
public class DigitalReadingProgressController {
    private final DigitalReadingProgressService service;

    public record Progress(@Min(1) @Max(100000) int pageNumber) {}

    @GetMapping
    public Progress get(@PathVariable Long titleId, Authentication auth) {
        return new Progress(service.getPage(auth.getName(), titleId));
    }

    @PutMapping
    public Progress save(@PathVariable Long titleId, @Valid @RequestBody Progress request,
                         Authentication auth) {
        return new Progress(service.savePage(auth.getName(), titleId, request.pageNumber()));
    }
}
