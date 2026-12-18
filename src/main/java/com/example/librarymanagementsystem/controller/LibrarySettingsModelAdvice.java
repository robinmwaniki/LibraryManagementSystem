package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import lombok.RequiredArgsConstructor;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Exposes the library's currency and fine settings to the pages that render monetary values. */
@ControllerAdvice(assignableTypes = {
        BorrowingWebController.class,
        MemberWebController.class,
        ReportController.class
})
@RequiredArgsConstructor
public class LibrarySettingsModelAdvice {
    private final LibrarySettingsService librarySettingsService;

    @ModelAttribute
    public void addLibrarySettings(Model model) {
        LibrarySettings settings = librarySettingsService.getSettings();
        model.addAttribute("librarySettings", settings);
    }
}
