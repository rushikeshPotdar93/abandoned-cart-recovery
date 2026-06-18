package com.rushikesh.cartrecovery.time;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * A controllable {@link Clock} for tests and the fake-clock verifier. Time only moves when the
 * caller advances it, which lets scheduling/dispatch scenarios fast-forward deterministically.
 */
public final class FakeClock implements Clock {

    private Instant current;

    public FakeClock(Instant start) {
        this.current = Objects.requireNonNull(start, "start");
    }

    @Override
    public Instant now() {
        return current;
    }

    /** Move time forward by a non-negative duration. */
    public void advance(Duration amount) {
        Objects.requireNonNull(amount, "amount");
        if (amount.isNegative()) {
            throw new IllegalArgumentException("Cannot advance by a negative duration: " + amount);
        }
        current = current.plus(amount);
    }

    /** Jump to an absolute instant that must not be in the past relative to the current time. */
    public void advanceTo(Instant target) {
        Objects.requireNonNull(target, "target");
        if (target.isBefore(current)) {
            throw new IllegalArgumentException(
                    "Cannot move clock backwards from " + current + " to " + target);
        }
        current = target;
    }
}
