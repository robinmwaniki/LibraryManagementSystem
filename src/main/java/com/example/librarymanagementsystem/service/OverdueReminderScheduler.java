package com.example.librarymanagementsystem.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "library.notifications.enabled", havingValue = "true")
public class OverdueReminderScheduler {
    private final OverdueReminderService reminderService;

    @Scheduled(cron = "${library.notifications.reminder-cron:0 0 8 * * *}")
    public void scheduleReminders() {
        reminderService.scheduleDueReminders();
    }

    @Scheduled(cron = "${library.notifications.retry-cron:0 */30 * * * *}")
    public void retryEmailDelivery() {
        reminderService.retryPendingEmails();
    }

    @Scheduled(cron = "${library.notifications.sms-retry-cron:0 */30 * * * *}")
    public void retrySmsDelivery() {
        reminderService.retryPendingSms();
    }
}
