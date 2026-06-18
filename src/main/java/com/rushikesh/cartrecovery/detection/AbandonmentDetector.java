package com.rushikesh.cartrecovery.detection;

import com.rushikesh.cartrecovery.cart.Cart;
import com.rushikesh.cartrecovery.cart.CartEvent;
import com.rushikesh.cartrecovery.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Derives cart abandonment from a stream of {@link CartEvent}s.
 *
 * <p>Abandonment is computed, never stored: a cart is abandoned when it still has items, has not
 * been purchased, and there has been no meaningful activity for {@code inactivityThreshold}. Rapid
 * edits are "debounced" implicitly because each cart's last-activity timestamp only moves forward
 * (handled by the {@link Cart} aggregate), so a burst of edits collapses into a single advancing
 * timestamp rather than starting a timer per event (README §7.1).
 *
 * <p>Detection is poll-based: feed events via {@link #onEvent} and call {@link #detect()} (e.g. on
 * a scheduled tick). {@code detect()} returns only carts that have <em>newly</em> crossed the
 * threshold since the last poll, and re-emits if a returning user abandons again.
 *
 * <p>Not thread-safe; intended to run per partition/consumer thread.
 */
public final class AbandonmentDetector {

    private final AbandonmentPolicy policy;
    private final Clock clock;
    private final Map<String, Cart> carts = new HashMap<>();
    private final Map<String, Instant> emittedForActivityAt = new HashMap<>();

    public AbandonmentDetector(AbandonmentPolicy policy, Clock clock) {
        this.policy = Objects.requireNonNull(policy, "policy");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public void onEvent(CartEvent event) {
        Objects.requireNonNull(event, "event");
        carts.computeIfAbsent(event.cartId(), Cart::new).apply(event);
    }

    /** Returns carts that have newly become abandoned as of the current clock time. */
    public List<CartAbandoned> detect() {
        Instant now = clock.now();
        List<CartAbandoned> newlyAbandoned = new ArrayList<>();

        for (Cart cart : carts.values()) {
            if (isAbandoned(cart, now) && !alreadyEmitted(cart)) {
                Instant abandonedAt = cart.lastActivityAt().orElseThrow();
                newlyAbandoned.add(new CartAbandoned(
                        cart.cartId(), abandonedAt, now, cart.version(), cart.summary()));
                emittedForActivityAt.put(cart.cartId(), abandonedAt);
            }
        }
        return newlyAbandoned;
    }

    private boolean isAbandoned(Cart cart, Instant now) {
        if (cart.isPurchased() || cart.isEmpty()) {
            return false;
        }
        return cart.lastActivityAt()
                .map(last -> Duration.between(last, now).compareTo(policy.inactivityThreshold()) >= 0)
                .orElse(false);
    }

    private boolean alreadyEmitted(Cart cart) {
        return cart.lastActivityAt()
                .map(last -> last.equals(emittedForActivityAt.get(cart.cartId())))
                .orElse(false);
    }
}
