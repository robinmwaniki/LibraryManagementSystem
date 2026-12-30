package com.example.librarymanagementsystem.controller;
import org.springframework.security.core.Authentication;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
@Controller @PreAuthorize("hasRole('DIGITAL_READER')") public class DigitalReaderDashboardController {
 @GetMapping("/reader/dashboard") public String dashboard(Authentication auth,Model model){model.addAttribute("username",auth.getName());return "reader/dashboard";}
}