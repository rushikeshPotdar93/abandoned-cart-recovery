package com.rushikesh.cartrecovery.channel;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Base mock channel that records published intents instead of contacting a real provider (sends are
 * out of scope, README §13). Subclasses just declare their {@link ChannelType}.
 */
public abstract class RecordingChannel implements NotificationChannel {

    private final List<SendIntent> published = new CopyOnWriteArrayList<>();

    @Override
    public boolean publish(SendIntent intent) {
        published.add(Objects.requireNonNull(intent, "intent"));
        return true;
    }

    /** Intents this channel has "sent", in order. */
    public List<SendIntent> published() {
        return List.copyOf(published);
    }
}
