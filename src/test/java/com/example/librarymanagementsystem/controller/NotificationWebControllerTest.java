package com.example.librarymanagementsystem.controller;

import com.example.librarymanagementsystem.model.LibraryNotification;
import com.example.librarymanagementsystem.service.OverdueReminderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationWebControllerTest {
    @Mock private OverdueReminderService reminderService;

    @Test
    void listsNotificationsWithBoundedPaginationAndUnreadCount() {
        when(reminderService.getVisibleNotifications(any(Pageable.class))).thenReturn(Page.empty());
        when(reminderService.getUnreadCount()).thenReturn(3L);
        ExtendedModelMap model = new ExtendedModelMap();

        String view = new NotificationWebController(reminderService).list(-3, 500, model);

        assertEquals("notifications/list", view);
        assertEquals(100, model.getAttribute("pageSize"));
        assertEquals(3L, model.getAttribute("unreadCount"));
        verify(reminderService).getVisibleNotifications(argThat(pageable ->
                pageable.getPageNumber() == 0 && pageable.getPageSize() == 100));
    }

    @Test
    void marksNotificationReadAndRedirectsToCentre() {
        RedirectAttributesModelMap flash = new RedirectAttributesModelMap();

        String result = new NotificationWebController(reminderService).markAsRead(12L, flash);

        assertEquals("redirect:/notifications", result);
        verify(reminderService).markAsRead(12L);
        assertEquals("Notification marked as read.", flash.getFlashAttributes().get("success"));
    }
}
