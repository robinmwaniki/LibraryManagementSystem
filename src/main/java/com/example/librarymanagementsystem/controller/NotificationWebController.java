package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.OverdueReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/notifications")
@RequiredArgsConstructor
public class NotificationWebController {
    private final OverdueReminderService reminderService;

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page,
                       @RequestParam(defaultValue = "20") int size,
                       Model model) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(Math.max(5, size), 100);
        model.addAttribute("notifications", reminderService.getVisibleNotifications(
                PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "createdAt")
                        .and(Sort.by(Sort.Direction.DESC, "id")))));
        model.addAttribute("unreadCount", reminderService.getUnreadCount());
        model.addAttribute("pageSize", safeSize);
        return "notifications/list";
    }

    @PostMapping("/{id}/read")
    public String markAsRead(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            reminderService.markAsRead(id);
            redirectAttributes.addFlashAttribute("success", "Notification marked as read.");
        } catch (RuntimeException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/notifications";
    }
}
