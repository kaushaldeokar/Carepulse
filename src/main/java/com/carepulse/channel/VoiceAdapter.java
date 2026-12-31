package com.carepulse.channel;

import com.carepulse.common.PiiEncryptor;
import com.carepulse.message.DeliveryEventType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class VoiceAdapter extends AbstractChannelAdapter {

    public VoiceAdapter(PiiEncryptor encryptor, TemplateRenderer templates, MockProviderClient provider) {
        super(encryptor, templates, provider);
    }

    @Override
    public Channel channel() {
        return Channel.VOICE;
    }

    /** Script read out by a text-to-speech call. */
    @Override
    protected String render(String templateId, Contact c) {
        return templates.render(templateId, variables(c));
    }

    @Override
    protected String dispatch(Contact c, String payload) {
        return provider.deliver(Channel.VOICE, c.phone(), payload);
    }

    @Override
    public Optional<DeliveryEventType> parseCallback(Map<String, String> p) {
        return Optional.ofNullable(switch (p.getOrDefault("CallStatus", "")) {
            case "initiated" -> DeliveryEventType.SENT;
            case "completed" -> DeliveryEventType.DELIVERED;
            case "busy", "failed", "no-answer" -> DeliveryEventType.FAILED;
            default -> null;
        });
    }
}
