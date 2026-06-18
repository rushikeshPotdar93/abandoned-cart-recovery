package com.rushikesh.cartrecovery.cart;

import java.time.Instant;
import java.util.Optional;

/**
 * Immutable projection of a cart's state used for the strong read at dispatch time (README §2.2,
 * §7.5). Carries just what suppression needs to decide whether a notification should still fire.
 */
public record CartState(String cartId, boolean purchased, boolean empty, Instant lastActivityAt) {

    public Optional<Instant> lastActivity() {
        return Optional.ofNullable(lastActivityAt);
    }
}
