package com.carepulse.journey;

/** One link in the pre-send chain of responsibility. */
public interface PreSendCheck {
    CheckResult check(SendContext ctx);
}
