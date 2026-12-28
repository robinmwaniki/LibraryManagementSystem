package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.model.LibrarySettings;
import com.example.librarymanagementsystem.service.LibrarySettingsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.security.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(SettingsWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class SettingsWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private LibrarySettingsService settingsService;

    @Test
    void onlyAdministratorsCanViewLibrarySettings() throws Exception {
        when(settingsService.getSettings()).thenReturn(new LibrarySettings());

        mockMvc.perform(get("/settings").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(view().name("settings"))
                .andExpect(model().attributeExists("settings"));

        mockMvc.perform(get("/settings").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/settings").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/settings"))
                .andExpect(status().isUnauthorized());

        verify(settingsService).getSettings();
        verifyNoMoreInteractions(settingsService);
    }

    @Test
    void onlyAdministratorsCanUpdateLibrarySettings() throws Exception {
        for (var identity : new org.springframework.test.web.servlet.request.RequestPostProcessor[] {
                user("librarian").roles("LIBRARIAN"),
                user("member").roles("MEMBER"),
                user("hr").roles("HR")
        }) {
            mockMvc.perform(post("/settings")
                            .with(identity).with(csrf())
                            .param("loanPeriodDays", "21")
                            .param("finePerDay", "2.5")
                            .param("maxFine", "100")
                            .param("currencyCode", "KES")
                            .param("emailNotificationsEnabled", "true"))
                    .andExpect(status().isForbidden());
        }

        verifyNoInteractions(settingsService);
    }

    @Test
    void administratorCanUpdateLibrarySettingsAndNotificationChannels() throws Exception {
        LibrarySettings settings = new LibrarySettings();
        when(settingsService.updateSettings(21, 2.5, 100.0, "KES")).thenReturn(settings);
        when(settingsService.updateNotificationChannels(true, false, true)).thenReturn(settings);

        mockMvc.perform(post("/settings")
                        .with(user("admin").roles("ADMIN")).with(csrf())
                        .param("loanPeriodDays", "21")
                        .param("finePerDay", "2.5")
                        .param("maxFine", "100")
                        .param("currencyCode", "KES")
                        .param("emailNotificationsEnabled", "true")
                        .param("smsNotificationsEnabled", "false")
                        .param("inAppNotificationsEnabled", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/settings"));

        verify(settingsService).updateSettings(21, 2.5, 100.0, "KES");
        verify(settingsService).updateNotificationChannels(true, false, true);
        verifyNoMoreInteractions(settingsService);
    }
}
