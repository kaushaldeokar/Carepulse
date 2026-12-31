package com.carepulse.channel;

import com.carepulse.common.PiiEncryptor;
import com.carepulse.message.DeliveryEventType;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
public class EmailAdapter extends AbstractChannelAdapter {

    public EmailAdapter(PiiEncryptor encryptor, TemplateRenderer templates, MockProviderClient provider) {
        super(encryptor, templates, provider);
    }

    @Override
    public Channel channel() {
        return Channel.EMAIL;
    }

    /** First line of the template is the subject, the rest is the body. */
    @Override
    protected String render(String templateId, Contact c) {
        return templates.render(templateId, variables(c));
    }

    @Override
    protected String dispatch(Contact c, String payload) {
        return provider.deliver(Channel.EMAIL, c.email(), payload);
    }

    @Override
    public Optional<DeliveryEventType> parseCallback(Map<String, String> p) {
        return Optional.ofNullable(switch (p.getOrDefault("event", "")) {
            case "processed" -> DeliveryEventType.SENT;
            case "delivered" -> DeliveryEventType.DELIVERED;
            case "open" -> DeliveryEventType.READ;
            case "click" -> DeliveryEventType.CLICKED;
            case "bounce", "dropped" -> DeliveryEventType.FAILED;
            default -> null;
        });
    }
}
