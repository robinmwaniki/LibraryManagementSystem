package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.DigitalBookmark;
import com.example.librarymanagementsystem.service.DigitalBookmarkService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDateTime;
import java.util.List;

@RestController @RequestMapping("/api/digital-titles/{titleId}/bookmarks")
@PreAuthorize("hasRole('MEMBER')") @RequiredArgsConstructor
public class DigitalBookmarkController {
    private final DigitalBookmarkService service;
    public record BookmarkRequest(@Min(1) @Max(100000) int pageNumber, @Size(max=120) String label) {}
    public record BookmarkResponse(Long id, int pageNumber, String label, LocalDateTime createdAt) {
        static BookmarkResponse from(DigitalBookmark b) { return new BookmarkResponse(b.getId(), b.getPageNumber(), b.getLabel(), b.getCreatedAt()); }
    }
    @GetMapping
    public List<BookmarkResponse> list(@PathVariable Long titleId, Authentication auth) {
        return service.list(auth.getName(), titleId).stream().map(BookmarkResponse::from).toList();
    }
    @PostMapping
    public BookmarkResponse create(@PathVariable Long titleId, @Valid @RequestBody BookmarkRequest request, Authentication auth) {
        return BookmarkResponse.from(service.create(auth.getName(), titleId, request.pageNumber(), request.label()));
    }
    @DeleteMapping("/{bookmarkId}")
    public void delete(@PathVariable Long titleId, @PathVariable Long bookmarkId, Authentication auth) {
        service.delete(auth.getName(), titleId, bookmarkId);
    }
}
