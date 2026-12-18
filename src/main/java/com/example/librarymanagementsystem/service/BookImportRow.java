package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.dto.BookDTO;
import java.util.List;

public record BookImportRow(int rowNumber, BookDTO book, List<String> errors,
                            boolean duplicate, String duplicateReason) {
    public boolean isValid() {
        return errors.isEmpty() && !duplicate;
    }
}
