package com.example.librarymanagementsystem.service;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class IsbnValidatorTest {
    @Test void acceptsAndNormalizesValidIsbn13() {
        assertEquals("9780306406157", IsbnValidator.normalizeAndValidate("978-0-306-40615-7"));
    }
    @Test void acceptsValidIsbn10AndXCheckDigit() {
        assertEquals("0306406152", IsbnValidator.normalizeAndValidate("0-306-40615-2"));
        assertEquals("080442957X", IsbnValidator.normalizeAndValidate("0-8044-2957-X"));
    }
    @Test void rejectsInvalidCheckDigitsAndLengths() {
        assertThrows(IllegalArgumentException.class, () -> IsbnValidator.normalizeAndValidate("9780306406158"));
        assertThrows(IllegalArgumentException.class, () -> IsbnValidator.normalizeAndValidate("1234567"));
    }
}
