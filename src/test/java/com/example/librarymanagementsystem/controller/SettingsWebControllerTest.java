package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SettingsWebControllerTest {
    @Mock private LibrarySettingsService settingsService;

    @Test
    void settingsPageLoadsCurrentPolicy() {
        LibrarySettings settings = new LibrarySettings();
        settings.setLoanPeriodDays(21);
        when(settingsService.getSettings()).thenReturn(settings);

        ExtendedModelMap model = new ExtendedModelMap();
        SettingsWebController controller = new SettingsWebController(settingsService);

        assertEquals("settings", controller.showSettings(model));
        assertSame(settings, model.getAttribute("settings"));
    }

    @Test
    void successfulUpdateRedirectsWithConfirmation() {
        when(settingsService.updateSettings(21, 2.5, 100.0, "KES")).thenReturn(new LibrarySettings());

        RedirectAttributesModelMap redirect = new RedirectAttributesModelMap();
        SettingsWebController controller = new SettingsWebController(settingsService);

        assertEquals("redirect:/settings", controller.updateSettings(21, 2.5, 100.0, "KES", false, true, false,
                new ExtendedModelMap(), redirect));
        assertEquals("Settings updated successfully!", redirect.getFlashAttributes().get("success"));
        verify(settingsService).updateNotificationChannels(false, true, false);
    }

    @Test
    void invalidUpdateReturnsSettingsWithError() {
        when(settingsService.updateSettings(0, -1.0, null, "KES"))
                .thenThrow(new IllegalArgumentException("Loan period must be at least 1 day"));
        LibrarySettings settings = new LibrarySettings();
        when(settingsService.getSettings()).thenReturn(settings);

        ExtendedModelMap model = new ExtendedModelMap();
        SettingsWebController controller = new SettingsWebController(settingsService);

        assertEquals("settings", controller.updateSettings(0, -1.0, null, "KES", false, false, false,
                model, new RedirectAttributesModelMap()));
        assertEquals("Loan period must be at least 1 day", model.getAttribute("error"));
        assertSame(settings, model.getAttribute("settings"));
    }
}
