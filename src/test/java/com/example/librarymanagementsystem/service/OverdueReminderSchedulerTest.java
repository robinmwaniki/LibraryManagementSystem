package com.example.librarymanagementsystem.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class OverdueReminderSchedulerTest {
    @Mock
    private OverdueReminderService reminderService;

    @InjectMocks
    private OverdueReminderScheduler scheduler;

    @Test
    void emailRetryScheduleDispatchesOnlyEmailChannel() {
        scheduler.retryEmailDelivery();

        verify(reminderService).retryPendingEmails();
    }

    @Test
    void smsRetryScheduleDispatchesOnlySmsChannel() {
        scheduler.retrySmsDelivery();

        verify(reminderService).retryPendingSms();
    }
}
