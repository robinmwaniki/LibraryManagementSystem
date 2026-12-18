package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.OverdueReminderService;
import lombok.RequiredArgsConstructor;
import org.springframework.ui.Model;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
@ConditionalOnBean(OverdueReminderService.class)
@RequiredArgsConstructor
public class NotificationModelAdvice {
    private final OverdueReminderService reminderService;

    @ModelAttribute
    public void addUnreadNotificationCount(Model model) {
        model.addAttribute("unreadNotificationCount", reminderService.getUnreadCount());
    }
}
