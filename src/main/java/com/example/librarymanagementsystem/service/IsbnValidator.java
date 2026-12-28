package com.example.librarymanagementsystem.service;

import java.util.Locale;

public final class IsbnValidator {
    private IsbnValidator() {}

    public static String normalizeAndValidate(String value) {
        if (value == null) throw new IllegalArgumentException("Enter an ISBN-10 or ISBN-13.");
        String isbn = value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (isbn.matches("\\d{13}")) {
            int sum = 0;
            for (int i = 0; i < 13; i++) sum += (isbn.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
            if (sum % 10 == 0) return isbn;
        } else if (isbn.matches("\\d{9}[0-9X]")) {
            int sum = 0;
            for (int i = 0; i < 10; i++) sum += (isbn.charAt(i) == 'X' ? 10 : isbn.charAt(i) - '0') * (10 - i);
            if (sum % 11 == 0) return isbn;
        }
        throw new IllegalArgumentException("ISBN is not a valid ISBN-10 or ISBN-13.");
    }
}
