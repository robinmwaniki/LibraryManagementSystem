package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Member;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EmailNotificationProvider implements NotificationChannelProvider {
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    @Value("${library.notifications.from:}") private String configuredFrom;
    @Value("${spring.mail.username:}") private String mailUsername;
    @Value("${spring.mail.host:}") private String mailHost;

    @Override public Channel channel() { return Channel.EMAIL; }

    @Override
    public void send(Member recipient, String subject, String body) {
        if (recipient.getEmail() == null || recipient.getEmail().isBlank()) {
            throw new IllegalStateException("Member email address is missing.");
        }
        if (mailHost == null || mailHost.isBlank()) {
            throw new IllegalStateException("SMTP is not configured; set MAIL_HOST and mail credentials.");
        }
        JavaMailSender sender = mailSenderProvider.getIfAvailable();
        if (sender == null) {
            throw new IllegalStateException("SMTP is not configured; set MAIL_HOST and mail credentials.");
        }
        SimpleMailMessage message = new SimpleMailMessage();
        String from = configuredFrom == null || configuredFrom.isBlank() ? mailUsername : configuredFrom;
        if (from != null && !from.isBlank()) message.setFrom(from);
        message.setTo(recipient.getEmail());
        message.setSubject(subject);
        message.setText(body);
        sender.send(message);
    }
}