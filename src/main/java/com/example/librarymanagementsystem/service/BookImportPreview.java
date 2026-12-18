package com.example.librarymanagementsystem.service;

import java.util.List;

public record BookImportPreview(String token, List<BookImportRow> rows) {
    public long validCount() { return rows.stream().filter(BookImportRow::isValid).count(); }
    public long duplicateCount() { return rows.stream().filter(BookImportRow::duplicate).count(); }
    public long invalidCount() { return rows.stream().filter(row -> !row.errors().isEmpty()).count(); }
}
