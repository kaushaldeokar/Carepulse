package com.carepulse.journey;

import com.carepulse.channel.Channel;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Defers (never drops) SMS/voice/push sent during the patient's local quiet hours. Email is exempt. */
@Component
@Order(3)
public class QuietHoursCheck implements PreSendCheck {

    private final boolean enabled;
    private final LocalTime start;
    private final LocalTime end;

    public QuietHoursCheck(@Value("${carepulse.quiet-hours.enabled:true}") boolean enabled,
                           @Value("${carepulse.quiet-hours.start:21:00}") String start,
                           @Value("${carepulse.quiet-hours.end:08:00}") String end) {
        this.enabled = enabled;
        this.start = LocalTime.parse(start);
        this.end = LocalTime.parse(end);
    }

    @Override
    public CheckResult check(SendContext ctx) {
        if (!enabled || ctx.step().getChannel() == Channel.EMAIL) {
            return CheckResult.pass();
        }
        ZonedDateTime local = ctx.now().atZone(zoneOf(ctx.patient().getTimezone()));
        if (!isQuiet(local.toLocalTime())) {
            return CheckResult.pass();
        }
        ZonedDateTime resume = local.with(end);
        if (!resume.isAfter(local)) {
            resume = resume.plusDays(1);
        }
        return CheckResult.defer("Quiet hours", resume.toInstant());
    }

    private boolean isQuiet(LocalTime t) {
        return start.isAfter(end)
                ? !t.isBefore(start) || t.isBefore(end)
                : !t.isBefore(start) && t.isBefore(end);
    }

    private static ZoneId zoneOf(String tz) {
        try {
            return ZoneId.of(tz);
        } catch (DateTimeException | NullPointerException e) {
            return ZoneOffset.UTC;
        }
    }
}
