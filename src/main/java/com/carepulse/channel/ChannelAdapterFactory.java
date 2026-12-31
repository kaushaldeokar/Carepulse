package com.carepulse.channel;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Factory: resolves the adapter for a channel. Adapters self-register through Spring's injected list. */
@Component
public class ChannelAdapterFactory {

    private final Map<Channel, ChannelAdapter> adapters = new EnumMap<>(Channel.class);

    public ChannelAdapterFactory(List<ChannelAdapter> all) {
        all.forEach(a -> adapters.put(a.channel(), a));
    }

    public ChannelAdapter forChannel(Channel channel) {
        ChannelAdapter adapter = adapters.get(channel);
        if (adapter == null) {
            throw new IllegalArgumentException("No adapter for channel " + channel);
        }
        return adapter;
    }
}
