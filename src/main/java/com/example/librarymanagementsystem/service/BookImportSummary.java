package com.example.librarymanagementsystem.service;

import java.util.List;

public record BookImportSummary(int importedCount, int skippedCount, int failedCount,
                                List<String> failures) {
}
