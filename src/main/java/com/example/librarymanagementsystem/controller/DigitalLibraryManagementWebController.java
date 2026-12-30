package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.dto.DigitalTitleRequest;
import com.example.librarymanagementsystem.model.DigitalTitle;
import com.example.librarymanagementsystem.repository.DigitalTitleRepository;
import com.example.librarymanagementsystem.service.DigitalContentService;
import com.example.librarymanagementsystem.service.DigitalTitleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
public class DigitalLibraryManagementWebController {
    private final DigitalTitleService titles;
    private final DigitalTitleRepository digitalTitles;
    private final DigitalContentService content;

    @GetMapping("/digital-library/manage")
    public String manage(@RequestParam(defaultValue = "0") int page, Model model) {
        populate(model, page);
        return "staff/digital-library-manage";
    }

    @PostMapping("/digital-library/manage/titles")
    public String create(@Valid @ModelAttribute("titleForm") DigitalTitleRequest request,
                         BindingResult binding, Model model, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            populate(model, 0);
            model.addAttribute("formErrors", binding.getAllErrors());
            return "staff/digital-library-manage";
        }
        try {
            titles.create(request);
            redirect.addFlashAttribute("success", "Digital title created. It must pass rights review before any file can be uploaded or read.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/digital-library/manage";
    }

    @PostMapping("/digital-library/manage/{id}/update")
    public String update(@PathVariable Long id, @Valid @ModelAttribute DigitalTitleRequest request,
                         BindingResult binding, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            redirect.addFlashAttribute("error", "The title details are invalid. Check the required fields and loan policy values.");
            return "redirect:/digital-library/manage";
        }
        try {
            titles.update(id, request);
            redirect.addFlashAttribute("success", "Digital title details updated. Changes to rights or loan policy require a fresh rights review.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/digital-library/manage";
    }

    @PostMapping("/digital-library/manage/{id}/upload")
    public String upload(@PathVariable Long id, @RequestParam("file") MultipartFile file,
                         Authentication authentication, RedirectAttributes redirect) {
        try {
            content.upload(id, file, authentication.getName());
            redirect.addFlashAttribute("success", "Digital file uploaded to private storage.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/digital-library/manage";
    }

    @PostMapping("/digital-library/manage/{id}/remove-content")
    public String removeContent(@PathVariable Long id, Authentication authentication, RedirectAttributes redirect) {
        try {
            content.remove(id, authentication.getName());
            redirect.addFlashAttribute("success", "Private digital file removed. The title remains in the catalogue but cannot be read until a new file is uploaded.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/digital-library/manage";
    }

    @PostMapping("/digital-library/manage/{id}/archive")
    public String archive(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            titles.archive(id);
            redirect.addFlashAttribute("success", "Digital title archived.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/digital-library/manage";
    }

    private void populate(Model model, int page) {
        model.addAttribute("titles", digitalTitles.findAll(PageRequest.of(Math.max(0, page), 50,
                Sort.by(Sort.Direction.DESC, "createdAt"))));
        DigitalTitleRequest titleForm = new DigitalTitleRequest();
        titleForm.setLanguage("en");
        model.addAttribute("titleForm", titleForm);
        model.addAttribute("formats", DigitalTitle.Format.values());
        model.addAttribute("rightsStatuses", DigitalTitle.RightsStatus.values());
    }
}
