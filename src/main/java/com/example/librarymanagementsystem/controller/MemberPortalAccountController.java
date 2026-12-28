package com.example.librarymanagementsystem.controller;
import com.example.librarymanagementsystem.service.LibraryUserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller @RequiredArgsConstructor @PreAuthorize("hasRole('ADMIN')")
public class MemberPortalAccountController {
 private final LibraryUserService users;
 @PostMapping("/members/{memberId}/portal-account")
 public String create(@PathVariable Long memberId,@RequestParam String username,@RequestParam String temporaryPassword,
  org.springframework.security.core.Authentication auth,RedirectAttributes ra) {
  try {users.createMemberAccount(memberId,username,temporaryPassword,auth.getName());ra.addFlashAttribute("success","Member portal account created. Share temporary credentials securely.");}
  catch(RuntimeException ex){ra.addFlashAttribute("error",ex.getMessage());} return "redirect:/members/edit/"+memberId;
 }
}