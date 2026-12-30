package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.LibraryUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class MemberRegistrationController {
    private final LibraryUserService users;

    @GetMapping("/register")
    public String register(Model model) {
        return "register";
    }

    @PostMapping("/register")
    public String submit(@RequestParam Long membershipId,
                         @RequestParam String email,
                         @RequestParam String username,
                         @RequestParam String password,
                         @RequestParam String confirmPassword,
                         RedirectAttributes redirect) {
        if (password == null || !password.equals(confirmPassword)) {
            redirect.addFlashAttribute("error", "The passwords do not match.");
            return "redirect:/register";
        }
        try {
            users.requestMemberAccount(membershipId, email, username, password);
            redirect.addFlashAttribute("submitted", true);
        } catch (IllegalArgumentException | IllegalStateException ex) {
            // Keep membership lookup failures generic to avoid exposing member records.
            redirect.addFlashAttribute("error", ex.getMessage());
            return "redirect:/register";
        }
        return "redirect:/register?submitted";
    }
}
