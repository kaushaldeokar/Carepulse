package com.carepulse.channel;

import com.carepulse.common.PiiEncryptor;
import com.carepulse.message.DeliveryEventType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class PushAdapter extends AbstractChannelAdapter {

    public PushAdapter(PiiEncryptor encryptor, TemplateRenderer templates, MockProviderClient provider) {
        super(encryptor, templates, provider);
    }

    @Override
    public Channel channel() {
        return Channel.PUSH;
    }

    @Override
    protected String render(String templateId, Contact c) {
        return templates.render(templateId, variables(c));
    }

    /** Device tokens are out of scope; the mock addresses the patient by reference. */
    @Override
    protected String dispatch(Contact c, String payload) {
        return provider.deliver(Channel.PUSH, "push:" + c.patientRef(), payload);
    }

    @Override
    public Optional<DeliveryEventType> parseCallback(Map<String, String> p) {
        return Optional.ofNullable(switch (p.getOrDefault("status", "")) {
            case "delivered" -> DeliveryEventType.DELIVERED;
            case "opened" -> DeliveryEventType.READ;
            case "error" -> DeliveryEventType.FAILED;
            default -> null;
        });
    }
}
