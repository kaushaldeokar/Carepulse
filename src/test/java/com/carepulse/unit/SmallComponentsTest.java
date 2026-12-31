package com.carepulse.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.carepulse.channel.TemplateRenderer;
import com.carepulse.common.LogRedactionConverter;
import com.carepulse.common.PiiEncryptor;
import com.carepulse.message.IdempotencyKey;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class SmallComponentsTest {

    @Test
    void templateSubstitutesVariables_andBlanksUnknownOnes() {
        String out = TemplateRenderer.substitute("Hi {{firstName}} {{ lastName }}, {{missing}}!",
                Map.of("firstName", "Ada", "lastName", "$Lovelace\\"));
        assertThat(out).isEqualTo("Hi Ada $Lovelace\\, !");
    }

    @Test
    void renderer_loadsClasspathTemplates_andRejectsUnsafeIds() {
        TemplateRenderer renderer = new TemplateRenderer();
        assertThat(renderer.render("appointment_reminder_sms", Map.of("firstName", "Ada"))).startsWith("Hi Ada");
        assertThat(renderer.exists("../application")).isFalse();
        assertThatThrownBy(() -> renderer.render("nope", Map.of())).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void idempotencyKey_hasDocumentedFormat() {
        UUID campaign = UUID.randomUUID();
        UUID step = UUID.randomUUID();
        assertThat(IdempotencyKey.of(campaign, "p1", step, 2)).isEqualTo(campaign + ":p1:" + step + ":2");
    }

    @Test
    void piiEncryptor_roundTrips_andUsesRandomIv() {
        PiiEncryptor enc = new PiiEncryptor("unit-test-encryption-key");
        byte[] a = enc.encrypt("ada@example.com");
        byte[] b = enc.encrypt("ada@example.com");
        assertThat(a).isNotEqualTo(b);
        assertThat(new String(a)).doesNotContain("ada");
        assertThat(enc.decrypt(a)).isEqualTo("ada@example.com");
        assertThat(enc.encrypt(null)).isNull();
        assertThatThrownBy(() -> new PiiEncryptor("unit-test-other-key-xx").decrypt(a))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void logRedaction_masksEmailsAndPhones() {
        String out = LogRedactionConverter.redact("Sent to ada@example.com and +1 (555) 010-9999, ref p-42");
        assertThat(out).isEqualTo("Sent to *** and ***, ref p-42");
        assertThat(LogRedactionConverter.redact("call +15550001111 or 5550001111")).isEqualTo("call *** or ***");
        String untouched = "Java 17.0.17 at 22:41:15.477 on 2026-01-01 step 3";
        assertThat(LogRedactionConverter.redact(untouched)).isEqualTo(untouched);
        assertThat(LogRedactionConverter.redact(null)).isNull();
    }
}
