package com.carepulse.journey;

import com.carepulse.suppression.SuppressionListRepository;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(2)
public class SuppressionCheck implements PreSendCheck {

    private final SuppressionListRepository suppressions;

    public SuppressionCheck(SuppressionListRepository suppressions) {
        this.suppressions = suppressions;
    }

    @Override
    public CheckResult check(SendContext ctx) {
        return suppressions.isSuppressed(ctx.patient().getId(), ctx.now())
                ? CheckResult.suppress("Patient is on the suppression list")
                : CheckResult.pass();
    }
}
