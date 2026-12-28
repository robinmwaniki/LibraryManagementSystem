package com.example.librarymanagementsystem.controller;

import java.util.Map;
import java.util.Optional;

interface IsbnMetadataProvider {
    Optional<Map<String, Object>> lookup(String isbn);
}
