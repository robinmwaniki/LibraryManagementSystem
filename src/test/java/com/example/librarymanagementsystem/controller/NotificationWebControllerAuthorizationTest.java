package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.config.SecurityConfig;
import com.example.librarymanagementsystem.service.OverdueReminderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.Page;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(NotificationWebController.class)
@Import(SecurityConfig.class)
@TestPropertySource(properties = {
        "library.security.admin.username=test-admin",
        "library.security.admin.password=test-password"
})
class NotificationWebControllerAuthorizationTest {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private OverdueReminderService reminderService;

    @Test
    void onlyLibraryStaffCanViewNotificationCentre() throws Exception {
        when(reminderService.getVisibleNotifications(any())).thenReturn(Page.empty());
        when(reminderService.getUnreadCount()).thenReturn(0L);

        mockMvc.perform(get("/notifications").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/notifications").with(user("librarian").roles("LIBRARIAN")))
                .andExpect(status().isOk());
        mockMvc.perform(get("/notifications").with(user("member").roles("MEMBER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/notifications").with(user("hr-user").roles("HR_MANAGER")))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/notifications"))
                .andExpect(status().isUnauthorized());

        verify(reminderService, times(2)).getVisibleNotifications(any());
        verify(reminderService, times(2)).getUnreadCount();
    }

    @Test
    void onlyLibraryStaffCanMarkNotificationsRead() throws Exception {
        mockMvc.perform(post("/notifications/12/read")
                        .with(user("member").roles("MEMBER")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/notifications/12/read")
                        .with(user("hr-user").roles("HR_MANAGER")).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/notifications/12/read")
                        .with(user("librarian").roles("LIBRARIAN")).with(csrf()))
                .andExpect(status().is3xxRedirection());

        verify(reminderService).markAsRead(12L);
    }
}
