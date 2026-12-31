package com.carepulse.channel;

import com.carepulse.common.PiiEncryptor;
import com.carepulse.message.DeliveryEventType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class SmsAdapter extends AbstractChannelAdapter {

    public SmsAdapter(PiiEncryptor encryptor, TemplateRenderer templates, MockProviderClient provider) {
        super(encryptor, templates, provider);
    }

    @Override
    public Channel channel() {
        return Channel.SMS;
    }

    @Override
    protected String render(String templateId, Contact c) {
        String text = templates.render(templateId, variables(c));
        return text.length() > 160 ? text.substring(0, 157) + "..." : text;
    }

    @Override
    protected String dispatch(Contact c, String payload) {
        return provider.deliver(Channel.SMS, c.phone(), payload);
    }

    @Override
    public Optional<DeliveryEventType> parseCallback(Map<String, String> p) {
        return Optional.ofNullable(switch (p.getOrDefault("MessageStatus", "")) {
            case "sent" -> DeliveryEventType.SENT;
            case "delivered" -> DeliveryEventType.DELIVERED;
            case "failed", "undelivered" -> DeliveryEventType.FAILED;
            default -> null;
        });
    }
}
