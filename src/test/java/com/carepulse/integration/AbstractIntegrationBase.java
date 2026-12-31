package com.carepulse.integration;

import com.carepulse.channel.Channel;
import com.carepulse.preference.ConsentStatus;
import com.carepulse.preference.PreferenceService;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;

/** One shared Postgres container for every integration test class; schedulers are driven by hand. */
@SpringBootTest(properties = {
        "carepulse.scheduling.enabled=false",
        "carepulse.quiet-hours.enabled=false",
        "carepulse.provider.retry-delay-ms=10"})
abstract class AbstractIntegrationBase {

    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15");

    static {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected PreferenceService preferences;

    @BeforeEach
    void cleanDatabase() {
        jdbc.execute("TRUNCATE dead_letter, delivery_event, message, journey_instance, journey_step, campaign, "
                + "patient_action, suppression_list, patient_consent, patient, audit_log, outbox_event CASCADE");
    }

    protected void patient(String ref, String email, Map<Channel, ConsentStatus> consents) {
        preferences.createPatient(ref, "Ada", "Lovelace", email, "+15550001111", "UTC", consents);
    }

    protected long count(String sql, Object... args) {
        Long n = jdbc.queryForObject(sql, Long.class, args);
        return n == null ? 0 : n;
    }

    protected String string(String sql, Object... args) {
        return jdbc.queryForObject(sql, String.class, args);
    }

    /** Makes every live journey due right now. */
    protected void makeDue() {
        jdbc.update("UPDATE journey_instance SET next_action_at = now() - interval '1 second' "
                + "WHERE state IN ('ACTIVE', 'WAITING')");
    }
}
