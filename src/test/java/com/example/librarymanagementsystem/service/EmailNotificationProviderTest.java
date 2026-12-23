package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Member;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailNotificationProviderTest {
    private ObjectProvider<JavaMailSender> senderProvider;
    private JavaMailSender sender;
    private EmailNotificationProvider provider;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        senderProvider = mock(ObjectProvider.class);
        sender = mock(JavaMailSender.class);
        when(senderProvider.getIfAvailable()).thenReturn(sender);
        provider = new EmailNotificationProvider(senderProvider);
        ReflectionTestUtils.setField(provider, "configuredFrom", "library@example.org");
        ReflectionTestUtils.setField(provider, "mailUsername", "smtp-user@example.org");
        ReflectionTestUtils.setField(provider, "mailHost", "smtp.example.org");
    }

    @Test
    void sendsMessageToMemberUsingConfiguredFromAddress() {
        Member member = new Member();
        member.setEmail("reader@example.org");

        provider.send(member, "Book due soon", "Please return your book.");

        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        SimpleMailMessage sent = captor.getValue();
        assertArrayEquals(new String[]{"reader@example.org"}, sent.getTo());
        assertEquals("library@example.org", sent.getFrom());
        assertEquals("Book due soon", sent.getSubject());
        assertEquals("Please return your book.", sent.getText());
    }

    @Test
    void fallsBackToSmtpUsernameWhenFromAddressIsNotConfigured() {
        ReflectionTestUtils.setField(provider, "configuredFrom", "");
        Member member = new Member();
        member.setEmail("reader@example.org");

        provider.send(member, "Subject", "Body");

        var captor = org.mockito.ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(sender).send(captor.capture());
        assertEquals("smtp-user@example.org", captor.getValue().getFrom());
    }

    @Test
    void rejectsMissingMemberEmailBeforeAttemptingDelivery() {
        Member member = new Member();
        member.setEmail("  ");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> provider.send(member, "Subject", "Body"));

        assertEquals("Member email address is missing.", error.getMessage());
        verifyNoInteractions(senderProvider, sender);
    }

    @Test
    void reportsMissingSmtpHostBeforeResolvingMailSender() {
        ReflectionTestUtils.setField(provider, "mailHost", " ");
        Member member = new Member();
        member.setEmail("reader@example.org");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> provider.send(member, "Subject", "Body"));

        assertTrue(error.getMessage().contains("set MAIL_HOST"));
        verifyNoInteractions(senderProvider, sender);
    }

    @Test
    void reportsMissingSmtpSenderClearly() {
        when(senderProvider.getIfAvailable()).thenReturn(null);
        Member member = new Member();
        member.setEmail("reader@example.org");

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> provider.send(member, "Subject", "Body"));

        assertTrue(error.getMessage().contains("SMTP is not configured"));
        verifyNoInteractions(sender);
    }
}
