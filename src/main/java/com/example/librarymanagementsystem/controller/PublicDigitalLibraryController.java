package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.DigitalTitleService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequiredArgsConstructor
public class PublicDigitalLibraryController {
    private static final int MAX_SEARCH_LENGTH = 120;
    private static final int MAX_PAGE = 10_000;
    private static final int PAGE_SIZE = 12;

    private final DigitalTitleService titles;

    @GetMapping("/explore")
    public String explore(@RequestParam(defaultValue = "") String search,
                          @RequestParam(defaultValue = "0") int page,
                          Model model) {
        String normalizedSearch = search == null ? "" : search.trim();
        if (normalizedSearch.length() > MAX_SEARCH_LENGTH) {
            normalizedSearch = normalizedSearch.substring(0, MAX_SEARCH_LENGTH);
        }
        int boundedPage = Math.max(0, Math.min(page, MAX_PAGE));
        model.addAttribute("search", normalizedSearch);
        model.addAttribute("titles", titles.searchPubliclyDiscoverable(normalizedSearch,
                PageRequest.of(boundedPage, PAGE_SIZE, Sort.by(Sort.Direction.ASC, "title"))));
        return "public-digital-library";
    }
}
