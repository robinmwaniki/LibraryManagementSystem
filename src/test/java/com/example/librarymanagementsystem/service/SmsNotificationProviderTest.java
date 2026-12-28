package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class SmsNotificationProviderTest {
    private RestClient.Builder builder;
    private RestClient client;

    @BeforeEach
    void setUp() {
        builder = mock(RestClient.Builder.class);
        client = mock(RestClient.class);
        when(builder.clone()).thenReturn(builder);
        when(builder.requestFactory(any())).thenReturn(builder);
        when(builder.build()).thenReturn(client);
    }

    @Test
    void configuresBoundedConnectAndReadTimeoutsForSmsRequests() {
        new SmsNotificationProvider(builder, "https://sms.example.org/messages", "test-key", "LIBRARY",
                Duration.ofSeconds(2), Duration.ofSeconds(4));

        verify(builder).requestFactory(isA(JdkClientHttpRequestFactory.class));
        verify(builder).build();
    }

    @Test
    void rejectsPhoneNumbersThatAreNotInternationalE164BeforeCallingProvider() {
        SmsNotificationProvider provider = new SmsNotificationProvider(
                builder, "https://sms.example.org/messages", "test-key", "LIBRARY", Duration.ofSeconds(3), Duration.ofSeconds(5));
        Member member = new Member();
        member.setPhone("0700123456");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> provider.send(member, "Reminder", "Your book is due."));

        assertEquals("Member phone number must be in international format.", error.getMessage());
        verifyNoInteractions(client);
    }

    @Test
    void rejectsMissingEndpointOrApiKeyBeforeCallingProvider() {
        SmsNotificationProvider provider = new SmsNotificationProvider(
                builder, " ", " ", "LIBRARY", Duration.ofSeconds(3), Duration.ofSeconds(5));
        Member member = new Member();
        member.setPhone("+254700123456");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> provider.send(member, "Reminder", "Your book is due."));

        assertEquals("SMS provider is enabled but endpoint or API key is not configured.",
                error.getMessage());
        verifyNoInteractions(client);
    }

    @Test
    void rejectsNonHttpsProviderEndpointBeforeCallingProvider() {
        SmsNotificationProvider provider = new SmsNotificationProvider(
                builder, "http://sms.example.org/messages", "test-key", "LIBRARY", Duration.ofSeconds(3), Duration.ofSeconds(5));
        Member member = new Member();
        member.setPhone("+254700123456");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> provider.send(member, "Reminder", "Your book is due."));

        assertEquals("SMS provider endpoint must use HTTPS.", error.getMessage());
        verifyNoInteractions(client);
    }
}
