package com.rushikesh.cartrecovery.scheduling;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

/**
 * Configurable multi-step recovery journey: an ordered set of offsets measured from the moment of
 * abandonment. Offsets (and the number of steps) are tunable per experiment; the default is
 * 30 min / 1 hr / 24 hr (README §2.2).
 */
public record JourneyConfig(String journeyId, List<JourneyStep> steps) {

    public JourneyConfig {
        requireNonBlank(journeyId, "journeyId");
        Objects.requireNonNull(steps, "steps");
        if (steps.isEmpty()) {
            throw new IllegalArgumentException("journey must have at least one step");
        }
        steps = List.copyOf(steps);
    }

    /** Build a journey from raw offsets; step numbers are assigned sequentially from 1. */
    public static JourneyConfig ofOffsets(String journeyId, List<Duration> offsets) {
        Objects.requireNonNull(offsets, "offsets");
        List<JourneyStep> steps = IntStream.range(0, offsets.size())
                .mapToObj(i -> new JourneyStep(i + 1, offsets.get(i)))
                .toList();
        return new JourneyConfig(journeyId, steps);
    }

    public static JourneyConfig defaults() {
        return ofOffsets("abandoned-cart-default",
                List.of(Duration.ofMinutes(30), Duration.ofHours(1), Duration.ofHours(24)));
    }

    /** One step of a journey: which step number, and how long after abandonment it fires. */
    public record JourneyStep(int number, Duration offset) {
        public JourneyStep {
            if (number <= 0) {
                throw new IllegalArgumentException("step number must be positive but was " + number);
            }
            Objects.requireNonNull(offset, "offset");
            if (offset.isNegative()) {
                throw new IllegalArgumentException("offset must not be negative but was " + offset);
            }
        }
    }
}
