package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.service.DigitalContentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.IOException;

@RestController
@RequestMapping("/api/digital-titles/{titleId}/content")
@RequiredArgsConstructor
public class DigitalContentController {
    private final DigitalContentService content;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'LIBRARIAN')")
    public ResponseEntity<Void> upload(@PathVariable Long titleId, @RequestParam("file") MultipartFile file,
                                       Authentication authentication) {
        content.upload(titleId, file, authentication.getName());
        return ResponseEntity.noContent().build();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('MEMBER', 'DIGITAL_READER')")
    public ResponseEntity<StreamingResponseBody> read(@PathVariable Long titleId,
            @RequestHeader(value = HttpHeaders.RANGE, required = false) String range,
            Authentication authentication) {
        DigitalContentService.Content item;
        try {
            item = range == null
                    ? content.openForMember(titleId, authentication.getName())
                    : content.openForMember(titleId, authentication.getName(), range);
        } catch (DigitalContentService.InvalidByteRangeException ex) {
            return ResponseEntity.status(416)
                    .header(HttpHeaders.CONTENT_RANGE, "bytes */" + ex.getTotalLength())
                    .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                    .build();
        }
        StreamingResponseBody body = output -> {
            try (var input = item.stream()) {
                input.transferTo(output);
            } catch (IOException ex) {
                throw new IllegalStateException("Digital content stream failed.", ex);
            }
        };
        String filename = "digital-title-" + titleId + (item.format().name().equals("PDF") ? ".pdf" : ".epub");
        ResponseEntity.BodyBuilder response = item.partial()
                ? ResponseEntity.status(206)
                : ResponseEntity.ok();
        response.contentType(MediaType.parseMediaType(item.responseType()))
                .contentLength(item.contentLength())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename(filename).build().toString())
                .header("X-Content-Type-Options", "nosniff");
        if (item.partial()) {
            response.header(HttpHeaders.CONTENT_RANGE,
                    "bytes " + item.rangeStart() + "-" + item.rangeEnd() + "/" + item.totalLength());
        }
        return response.body(body);
    }
}
