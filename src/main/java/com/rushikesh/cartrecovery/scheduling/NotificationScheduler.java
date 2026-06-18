package com.rushikesh.cartrecovery.scheduling;

import com.rushikesh.cartrecovery.detection.CartAbandoned;
import com.rushikesh.cartrecovery.scheduling.JourneyConfig.JourneyStep;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Turns a {@link CartAbandoned} signal into persisted {@link NotificationJob}s, one per journey
 * step.
 *
 * <p>The defining invariant: {@code fireAt = abandonedAt + offset} (not {@code detectedAt + offset})
 * so detection delay never compounds into the user-facing send time (README §8).
 *
 * <p>Scheduling is idempotent on {@code (cartId, journeyId, step)}: steps that already exist are
 * left untouched, which means a re-emitted abandonment will not duplicate jobs or replay an
 * already-fired stage.
 */
public final class NotificationScheduler {

    private final JourneyConfig journey;
    private final JobStore store;

    public NotificationScheduler(JourneyConfig journey, JobStore store) {
        this.journey = Objects.requireNonNull(journey, "journey");
        this.store = Objects.requireNonNull(store, "store");
    }

    /** Schedules any not-yet-scheduled steps and returns the jobs newly created by this call. */
    public List<NotificationJob> schedule(CartAbandoned event) {
        Objects.requireNonNull(event, "event");
        List<NotificationJob> created = new ArrayList<>();

        for (JourneyStep step : journey.steps()) {
            IdempotencyKey key = new IdempotencyKey(event.cartId(), journey.journeyId(), step.number());
            if (store.find(key).isPresent()) {
                continue;
            }
            Instant fireAt = event.abandonedAt().plus(step.offset());
            NotificationJob job =
                    NotificationJob.scheduled(key, fireAt, event.abandonedAt(), event.summary());
            store.save(job);
            created.add(job);
        }
        return created;
    }

    /** Proactively cancel future steps for this cart's journey (purchase / opt-out / resume). */
    public int cancelJourney(String cartId, Instant asOf) {
        return store.deleteFutureJobs(cartId, journey.journeyId(), asOf);
    }
}
