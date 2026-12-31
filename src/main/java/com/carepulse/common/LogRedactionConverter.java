package com.carepulse.common;

import ch.qos.logback.classic.pattern.MessageConverter;
import ch.qos.logback.classic.spi.ILoggingEvent;
import java.util.regex.Pattern;

/**
 * Logback converter (Logback filters cannot rewrite messages) that masks emails and phone numbers.
 * Wired in logback-spring.xml as %redactedMsg.
 */
public class LogRedactionConverter extends MessageConverter {

    private static final Pattern EMAIL = Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");
    // Optional +country code, then 3 digit groups (9-12 digits total); separators limited to space, dot, dash.
    private static final Pattern PHONE = Pattern.compile(
            "(?<![\\w.])(?:\\+\\d{1,3}[\\s.-]?)?(?:\\(\\d{3,4}\\)|\\d{3,4})[\\s.-]?\\d{3,4}[\\s.-]?\\d{3,4}(?!\\w)");

    @Override
    public String convert(ILoggingEvent event) {
        return redact(super.convert(event));
    }

    public static String redact(String message) {
        if (message == null) {
            return null;
        }
        return PHONE.matcher(EMAIL.matcher(message).replaceAll("***")).replaceAll("***");
    }
}
