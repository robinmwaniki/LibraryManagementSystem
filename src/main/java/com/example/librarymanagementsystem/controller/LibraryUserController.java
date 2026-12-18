package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.LibraryUser;
import com.example.librarymanagementsystem.service.LibraryUserService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.annotation.Validated;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller @RequestMapping("/users") @RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Validated
public class LibraryUserController {
    private final LibraryUserService userService;

    @GetMapping
    public String list(Model model) {
        model.addAttribute("users", userService.findAll());
        model.addAttribute("roles", List.of(LibraryUser.Role.ADMIN, LibraryUser.Role.LIBRARIAN));
        return "users/list";
    }

    @PostMapping
    public String create(@RequestParam @NotBlank @Size(max=80) String username,
                         @RequestParam String password,
                         @RequestParam LibraryUser.Role role,
                         RedirectAttributes redirect) {
        try {
            userService.create(username, password, role);
            redirect.addFlashAttribute("success", "Account created successfully.");
        } catch (RuntimeException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/users";
    }

    @PostMapping("/{id}/role")
    public String changeRole(@PathVariable Long id, @RequestParam LibraryUser.Role role,
                             Authentication authentication, RedirectAttributes redirect) {
        try {
            userService.updateRole(id, role, authentication.getName());
            redirect.addFlashAttribute("success", "Account role updated.");
        } catch (RuntimeException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/users";
    }

    @PostMapping("/{id}/status")
    public String changeStatus(@PathVariable Long id, @RequestParam boolean enabled,
                               Authentication authentication, RedirectAttributes redirect) {
        try {
            LibraryUser target = userService.findAll().stream().filter(user -> user.getId().equals(id))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Account not found."));
            if (!enabled && target.getUsername().equalsIgnoreCase(authentication.getName())) {
                throw new IllegalStateException("You cannot disable your own account.");
            }
            userService.setEnabled(id, enabled, authentication.getName());
            redirect.addFlashAttribute("success", "Account status updated.");
        } catch (RuntimeException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/users";
    }
}