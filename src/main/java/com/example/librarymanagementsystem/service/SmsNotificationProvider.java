package com.example.librarymanagementsystem.service;

import com.example.librarymanagementsystem.model.Member;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;

import java.net.http.HttpClient;
import java.time.Duration;

import java.util.Map;

/**
 * Generic bearer-token JSON SMS adapter. Configure an endpoint implementing
 * POST {to, from, message}; provider credentials remain in environment secrets.
 */
@Component
@ConditionalOnProperty(prefix = "library.notifications.sms", name = "enabled", havingValue = "true")
public class SmsNotificationProvider implements NotificationChannelProvider {
    private final RestClient client;
    private final String endpoint;
    private final String apiKey;
    private final String senderId;

    public SmsNotificationProvider(RestClient.Builder builder,
            @Value("${library.notifications.sms.endpoint:}") String endpoint,
            @Value("${library.notifications.sms.api-key:}") String apiKey,
            @Value("${library.notifications.sms.sender-id:}") String senderId,
            @Value("${library.notifications.sms.connect-timeout:3s}") Duration connectTimeout,
            @Value("${library.notifications.sms.read-timeout:5s}") Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        this.client = builder.clone().requestFactory(requestFactory).build();
        this.endpoint = endpoint;
        this.apiKey = apiKey;
        this.senderId = senderId;
    }

    @Override public Channel channel() { return Channel.SMS; }

    @Override
    public void send(Member recipient, String subject, String body) {
        if (recipient.getPhone() == null || !recipient.getPhone().matches("^\\+[1-9]\\d{7,14}$")) {
            throw new IllegalStateException("Member phone number must be in international format.");
        }
        if (!StringUtils.hasText(endpoint) || !StringUtils.hasText(apiKey)) {
            throw new IllegalStateException("SMS provider is enabled but endpoint or API key is not configured.");
        }
        if (!endpoint.regionMatches(true, 0, "https://", 0, 8)) {
            throw new IllegalStateException("SMS provider endpoint must use HTTPS.");
        }
        client.post().uri(endpoint).header("Authorization", "Bearer " + apiKey)
                .body(Map.of("to", recipient.getPhone(), "from", senderId == null ? "" : senderId,
                        "message", body))
                .retrieve().toBodilessEntity();
    }
}