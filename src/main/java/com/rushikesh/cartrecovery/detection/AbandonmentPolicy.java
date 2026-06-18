package com.rushikesh.cartrecovery.detection;

import java.time.Duration;
import java.util.Objects;

/**
 * Tunable rules for abandonment detection. {@code inactivityThreshold} is the "X minutes of no
 * meaningful activity" window from the design doc (default 30 min).
 */
public record AbandonmentPolicy(Duration inactivityThreshold) {

    public AbandonmentPolicy {
        Objects.requireNonNull(inactivityThreshold, "inactivityThreshold");
        if (inactivityThreshold.isNegative() || inactivityThreshold.isZero()) {
            throw new IllegalArgumentException(
                    "inactivityThreshold must be positive but was " + inactivityThreshold);
        }
    }

    public static AbandonmentPolicy ofInactivityMinutes(long minutes) {
        return new AbandonmentPolicy(Duration.ofMinutes(minutes));
    }

    public static AbandonmentPolicy defaults() {
        return ofInactivityMinutes(30);
    }
}
