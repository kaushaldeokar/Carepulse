package com.carepulse.channel;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Renders classpath templates (templates/{id}.txt) with {{variable}} substitution. */
@Component
public class TemplateRenderer {

    private static final Pattern VAR = Pattern.compile("\\{\\{\\s*(\\w+)\\s*}}");
    private static final Pattern SAFE_ID = Pattern.compile("[A-Za-z0-9_-]+");

    private final Map<String, String> cache = new ConcurrentHashMap<>();

    public boolean exists(String templateId) {
        return templateId != null && SAFE_ID.matcher(templateId).matches()
                && getClass().getResource("/templates/" + templateId + ".txt") != null;
    }

    public String render(String templateId, Map<String, String> variables) {
        if (!exists(templateId)) {
            throw new IllegalArgumentException("Unknown template: " + templateId);
        }
        return substitute(cache.computeIfAbsent(templateId, this::load), variables);
    }

    /** Unknown variables render as empty strings. */
    public static String substitute(String template, Map<String, String> variables) {
        Matcher m = VAR.matcher(template);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            m.appendReplacement(out, Matcher.quoteReplacement(variables.getOrDefault(m.group(1), "")));
        }
        m.appendTail(out);
        return out.toString();
    }

    private String load(String templateId) {
        try (InputStream in = getClass().getResourceAsStream("/templates/" + templateId + ".txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read template " + templateId, e);
        }
    }
}
