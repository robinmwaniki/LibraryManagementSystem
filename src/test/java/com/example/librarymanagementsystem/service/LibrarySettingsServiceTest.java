package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.repository.LibrarySettingsRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibrarySettingsServiceTest {
    @Mock private LibrarySettingsRepository settingsRepository;
    @InjectMocks private LibrarySettingsService librarySettingsService;

    @Test
    void savesCurrencyCodeInNormalizedIsoFormat() {
        LibrarySettings settings = new LibrarySettings();
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(settings));
        when(settingsRepository.save(any(LibrarySettings.class))).thenAnswer(call -> call.getArgument(0));

        LibrarySettings updated = librarySettingsService.updateSettings(21, 2.5, 100.0, "kes");

        assertEquals("KES", updated.getCurrencyCode());
        assertEquals(21, updated.getLoanPeriodDays());
        verify(settingsRepository).save(settings);
    }

    @Test
    void updatesGlobalNotificationChannelConfiguration() {
        LibrarySettings settings = new LibrarySettings();
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(settings));
        when(settingsRepository.save(any(LibrarySettings.class))).thenAnswer(call -> call.getArgument(0));

        LibrarySettings updated = librarySettingsService.updateNotificationChannels(false, true, false);

        assertFalse(updated.isEmailNotificationsEnabled());
        assertTrue(updated.isSmsNotificationsEnabled());
        assertFalse(updated.isInAppNotificationsEnabled());
        verify(settingsRepository).save(settings);
    }

    @Test
    void rejectsInvalidCurrencyCodesWithoutSavingSettings() {
        LibrarySettings settings = new LibrarySettings();
        when(settingsRepository.findById(1L)).thenReturn(Optional.of(settings));

        assertThrows(IllegalArgumentException.class,
                () -> librarySettingsService.updateSettings(14, 1.0, null, "not-a-currency"));
        verify(settingsRepository, never()).save(any(LibrarySettings.class));
    }
}
