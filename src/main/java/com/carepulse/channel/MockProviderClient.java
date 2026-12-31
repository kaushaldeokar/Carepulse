package com.carepulse.channel;

import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Component;

/**
 * Stand-in for Twilio/SendGrid/FCM. Lives in its own bean so the @Retryable proxy is actually applied
 * (self-invocation would bypass it). Fails deterministically when the destination contains "fail",
 * or randomly at carepulse.provider.failure-rate.
 */
@Component
public class MockProviderClient {

    private static final Logger log = LoggerFactory.getLogger(MockProviderClient.class);

    private final double failureRate;

    public MockProviderClient(@Value("${carepulse.provider.failure-rate:0.0}") double failureRate) {
        this.failureRate = failureRate;
    }

    @Retryable(retryFor = ProviderException.class,
            maxAttemptsExpression = "${carepulse.provider.max-attempts:3}",
            backoff = @Backoff(delayExpression = "${carepulse.provider.retry-delay-ms:1000}",
                    multiplierExpression = "${carepulse.provider.retry-multiplier:2}"))
    public String deliver(Channel channel, String destination, String payload) {
        if (destination == null || destination.isBlank()) {
            throw new ProviderException("No destination for " + channel);
        }
        if (destination.toLowerCase().contains("fail") || ThreadLocalRandom.current().nextDouble() < failureRate) {
            throw new ProviderException("Provider rejected " + channel + " message");
        }
        log.info("[MOCK-{}] delivered message ({} chars)", channel, payload.length());
        return "mock-" + channel.name().toLowerCase() + "-" + java.util.UUID.randomUUID();
    }
}
