package com.example.librarymanagementsystem.service;

import java.util.List;

public record MarcXmlImportSummary(int imported, List<String> recordControlNumbers) {
}