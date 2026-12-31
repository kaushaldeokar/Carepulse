package com.carepulse.journey;

import java.time.Instant;

/**
 * Outcome of a pre-send check.
 * PASS: continue down the chain. SKIP_CHANNEL: skip this step, try the next one.
 * SUPPRESS: end the journey. DEFER: try again at deferUntil.
 */
public record CheckResult(Outcome outcome, String reason, Instant deferUntil) {

    public enum Outcome { PASS, SKIP_CHANNEL, SUPPRESS, DEFER }

    private static final CheckResult PASS = new CheckResult(Outcome.PASS, null, null);

    public static CheckResult pass() {
        return PASS;
    }

    public static CheckResult skipChannel(String reason) {
        return new CheckResult(Outcome.SKIP_CHANNEL, reason, null);
    }

    public static CheckResult suppress(String reason) {
        return new CheckResult(Outcome.SUPPRESS, reason, null);
    }

    public static CheckResult defer(String reason, Instant until) {
        return new CheckResult(Outcome.DEFER, reason, until);
    }

    public boolean passed() {
        return outcome == Outcome.PASS;
    }
}
