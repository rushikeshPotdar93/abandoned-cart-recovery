package com.rushikesh.cartrecovery.detection;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;

import com.rushikesh.cartrecovery.cart.CartSummary;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * Emitted when a cart is determined to be abandoned.
 *
 * <p>{@code abandonedAt} is the time of the last meaningful activity — <em>not</em> the time the
 * detector noticed. Downstream scheduling computes {@code fire_at = abandonedAt + offset} so that
 * detection delay does not compound into the user-facing notification time (README §8).
 * {@code detectedAt} is retained purely for the latency budget / observability.
 */
public record CartAbandoned(
        String cartId,
        Instant abandonedAt,
        Instant detectedAt,
        long cartVersion,
        CartSummary summary) {

    public CartAbandoned {
        requireNonBlank(cartId, "cartId");
        Objects.requireNonNull(abandonedAt, "abandonedAt");
        Objects.requireNonNull(detectedAt, "detectedAt");
        Objects.requireNonNull(summary, "summary");
        if (detectedAt.isBefore(abandonedAt)) {
            throw new IllegalArgumentException(
                    "detectedAt " + detectedAt + " cannot precede abandonedAt " + abandonedAt);
        }
    }

    /** How long it took to notice the abandonment (detection latency budget). */
    public Duration detectionLatency() {
        return Duration.between(abandonedAt, detectedAt);
    }
}
