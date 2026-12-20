package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.MarcXmlImportSummary;
import com.example.librarymanagementsystem.service.MarcXmlService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/books/marcxml")
@RequiredArgsConstructor
public class MarcXmlController {
    private final MarcXmlService marcXmlService;

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<MarcXmlImportSummary> importCollection(@RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(marcXmlService.importCollection(file));
    }

    @GetMapping(value = "/export", produces = MediaType.APPLICATION_XML_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<String> exportCollection() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"catalogue-marcxml.xml\"")
                .contentType(MediaType.APPLICATION_XML)
                .body(marcXmlService.exportCollection());
    }
}