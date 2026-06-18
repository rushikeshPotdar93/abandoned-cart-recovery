package com.rushikesh.cartrecovery.channel;

import com.rushikesh.cartrecovery.personalization.RenderedMessage;
import com.rushikesh.cartrecovery.scheduling.IdempotencyKey;
import java.util.Objects;

/**
 * The "send-intent" published to a channel. Carries the idempotency key so a channel/provider can
 * deduplicate downstream. No real provider integration happens in this exercise.
 */
public record SendIntent(
        IdempotencyKey key, String cartId, ChannelType channel, RenderedMessage message) {

    public SendIntent {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(cartId, "cartId");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(message, "message");
    }
}
