package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.catalogue.ExternalBookDiscoveryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/digital-library/discovery")
@RequiredArgsConstructor
public class ExternalBookDiscoveryController {
    private final ExternalBookDiscoveryService discovery;

    @GetMapping
    public ResponseEntity<?> search(@RequestParam String query,
                                    @RequestParam(defaultValue = "8") int limit) {
        try {
            return ResponseEntity.ok(discovery.search(query, limit));
        } catch (IllegalArgumentException exception) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", exception.getMessage()));
        }
    }
}
