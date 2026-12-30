package com.example.librarymanagementsystem.controller;
import com.example.librarymanagementsystem.service.DigitalReaderRegistrationService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
@Controller @RequiredArgsConstructor
public class DigitalReaderRegistrationController {
 private final DigitalReaderRegistrationService registration;
 @GetMapping("/register/reader") public String page(){return "reader-register";}
 @PostMapping("/register/reader") public String submit(@RequestParam String email,@RequestParam String username,@RequestParam String password,@RequestParam String confirmPassword,RedirectAttributes ra){
  if(!password.equals(confirmPassword)){ra.addFlashAttribute("error","The passwords do not match.");return "redirect:/register/reader";}
  try{registration.register(email,username,password);return "redirect:/register/reader?submitted";}
  catch(IllegalArgumentException|IllegalStateException ex){ra.addFlashAttribute("error",ex.getMessage());return "redirect:/register/reader";}
 }
 @GetMapping("/verify-email") public String confirm(@RequestParam(required=false) String token,Model model){
  model.addAttribute("token",token);return "verify-email";
 }
 @PostMapping("/verify-email") public String verify(@RequestParam(required=false) String token,RedirectAttributes ra){
  try{registration.verify(token);return "redirect:/login?verified";}
  catch(IllegalArgumentException ex){ra.addFlashAttribute("verificationError",ex.getMessage());return "redirect:/register/reader";}
 }
}