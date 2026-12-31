package com.carepulse.channel;

import com.carepulse.common.PiiEncryptor;
import com.carepulse.journey.JourneyStep;
import com.carepulse.preference.Patient;
import java.util.Map;

/** Template Method: send() fixes the skeleton; subclasses supply render(), dispatch() and parseCallback(). */
public abstract class AbstractChannelAdapter implements ChannelAdapter {

    private final PiiEncryptor encryptor;
    protected final TemplateRenderer templates;
    protected final MockProviderClient provider;

    protected AbstractChannelAdapter(PiiEncryptor encryptor, TemplateRenderer templates, MockProviderClient provider) {
        this.encryptor = encryptor;
        this.templates = templates;
        this.provider = provider;
    }

    @Override
    public final SendResult send(Patient patient, JourneyStep step) {
        Contact contact = decrypt(patient);
        String payload = render(step.getTemplateId(), contact);
        try {
            return SendResult.ok(dispatch(contact, payload));
        } catch (ProviderException e) {
            return SendResult.failed(e.getMessage());
        }
    }

    protected abstract String render(String templateId, Contact contact);

    protected abstract String dispatch(Contact contact, String payload);

    protected Map<String, String> variables(Contact c) {
        return Map.of("firstName", nullToEmpty(c.firstName()), "lastName", nullToEmpty(c.lastName()));
    }

    private Contact decrypt(Patient p) {
        return new Contact(p.getPatientRef(),
                encryptor.decrypt(p.getFirstNameEnc()), encryptor.decrypt(p.getLastNameEnc()),
                encryptor.decrypt(p.getEmailEnc()), encryptor.decrypt(p.getPhoneEnc()));
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }
}
