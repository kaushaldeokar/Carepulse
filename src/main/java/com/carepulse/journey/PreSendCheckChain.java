package com.carepulse.journey;

import java.util.List;
import org.springframework.stereotype.Component;

/** Chain of responsibility: checks run in @Order sequence and the first non-PASS result short-circuits. */
@Component
public class PreSendCheckChain {

    private final List<PreSendCheck> checks;

    public PreSendCheckChain(List<PreSendCheck> checks) {
        this.checks = checks;
    }

    public CheckResult evaluate(SendContext ctx) {
        for (PreSendCheck check : checks) {
            CheckResult result = check.check(ctx);
            if (!result.passed()) {
                return result;
            }
        }
        return CheckResult.pass();
    }
}
