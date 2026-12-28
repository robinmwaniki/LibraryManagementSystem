package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Member;

/** Pluggable transport for a configured notification channel. */
public interface NotificationChannelProvider {
    enum Channel { EMAIL, SMS }
    Channel channel();
    void send(Member recipient, String subject, String body);
}