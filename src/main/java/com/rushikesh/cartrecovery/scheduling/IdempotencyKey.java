package com.rushikesh.cartrecovery.scheduling;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;
import static com.rushikesh.cartrecovery.common.Preconditions.requirePositive;

/**
 * Uniquely identifies a single notification within a journey: {@code (cartId, journeyId, step)}.
 * Used to guarantee at-most-once scheduling and dispatch per step (README §8).
 */
public record IdempotencyKey(String cartId, String journeyId, int step) {

    public IdempotencyKey {
        requireNonBlank(cartId, "cartId");
        requireNonBlank(journeyId, "journeyId");
        requirePositive(step, "step");
    }

    public String asString() {
        return cartId + ":" + journeyId + ":" + step;
    }
}
