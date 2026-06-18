package com.rushikesh.cartrecovery.channel;

/**
 * Strategy interface for delivery channels. The dispatcher selects an implementation by
 * {@link ChannelType} at trigger time, so new channels are added without touching core logic
 * (README §6, §13).
 */
public interface NotificationChannel {

    ChannelType type();

    /**
     * Publish the send-intent. Returns {@code true} only when the publish succeeded; the dispatcher
     * marks a job FIRED solely on a {@code true} result (publish-then-mark correctness).
     */
    boolean publish(SendIntent intent);
}
