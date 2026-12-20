package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.repository.LibrarySettingsRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Currency;
import java.util.Locale;

@Service
@RequiredArgsConstructor
@Transactional
public class LibrarySettingsService {

    private final LibrarySettingsRepository settingsRepository;

    /**
     * Returns the single settings row, creating it with sensible
     * defaults the first time the app runs.
     */
    public LibrarySettings getSettings() {
        return settingsRepository.findById(1L)
                .orElseGet(() -> settingsRepository.save(new LibrarySettings()));
    }

    /** Backward-compatible overload for callers that do not change currency. */
    public LibrarySettings updateSettings(Integer loanPeriodDays, Double finePerDay, Double maxFine) {
        return updateSettings(loanPeriodDays, finePerDay, maxFine, getSettings().getCurrencyCode());
    }

    public LibrarySettings updateSettings(Integer loanPeriodDays, Double finePerDay, Double maxFine,
                                           String currencyCode) {
        LibrarySettings settings = getSettings();

        if (loanPeriodDays == null || loanPeriodDays < 1) {
            throw new IllegalArgumentException("Loan period must be at least 1 day");
        }
        if (finePerDay == null || finePerDay < 0) {
            throw new IllegalArgumentException("Fine per day cannot be negative");
        }
        if (maxFine != null && maxFine < 0) {
            throw new IllegalArgumentException("Maximum fine cannot be negative");
        }

        String normalizedCurrency = currencyCode == null ? "" : currencyCode.trim().toUpperCase(Locale.ROOT);
        try {
            if (normalizedCurrency.length() != 3) {
                throw new IllegalArgumentException();
            }
            Currency.getInstance(normalizedCurrency);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Currency must be a valid ISO 4217 three-letter code.");
        }

        settings.setLoanPeriodDays(loanPeriodDays);
        settings.setFinePerDay(finePerDay);
        settings.setMaxFine(maxFine);
        settings.setCurrencyCode(normalizedCurrency);

        return settingsRepository.save(settings);
    }

    public LibrarySettings updateNotificationChannels(boolean emailEnabled, boolean smsEnabled, boolean inAppEnabled) {
        LibrarySettings settings = getSettings();
        settings.setEmailNotificationsEnabled(emailEnabled);
        settings.setSmsNotificationsEnabled(smsEnabled);
        settings.setInAppNotificationsEnabled(inAppEnabled);
        return settingsRepository.save(settings);
    }
}
