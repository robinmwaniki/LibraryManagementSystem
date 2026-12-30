package com.example.librarymanagementsystem.config;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/** Enables Google OAuth only when both credentials are supplied. */
public class GoogleOAuthConfiguredCondition implements Condition {
    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return StringUtils.hasText(context.getEnvironment().getProperty("GOOGLE_CLIENT_ID"))
                && StringUtils.hasText(context.getEnvironment().getProperty("GOOGLE_CLIENT_SECRET"));
    }
}
