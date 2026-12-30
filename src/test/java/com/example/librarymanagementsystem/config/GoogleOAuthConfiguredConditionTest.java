package com.example.librarymanagementsystem.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GoogleOAuthConfiguredConditionTest {
    private final GoogleOAuthConfiguredCondition condition = new GoogleOAuthConfiguredCondition();

    @Test
    void googleLoginRemainsDisabledWhenCredentialsAreMissing() {
        MockEnvironment environment = new MockEnvironment().withProperty("GOOGLE_CLIENT_ID", "client-id");
        assertFalse(condition.matches(context(environment), mock(AnnotatedTypeMetadata.class)));
    }

    @Test
    void googleLoginIsEnabledOnlyWhenBothCredentialsArePresent() {
        MockEnvironment environment = new MockEnvironment()
                .withProperty("GOOGLE_CLIENT_ID", "client-id")
                .withProperty("GOOGLE_CLIENT_SECRET", "client-secret");
        assertTrue(condition.matches(context(environment), mock(AnnotatedTypeMetadata.class)));
    }

    private ConditionContext context(Environment environment) {
        ConditionContext context = mock(ConditionContext.class);
        when(context.getEnvironment()).thenReturn(environment);
        return context;
    }
}
