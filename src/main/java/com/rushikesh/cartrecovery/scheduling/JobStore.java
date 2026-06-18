package com.rushikesh.cartrecovery.scheduling;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * Persistence boundary for scheduled jobs. Modelled as an interface so the in-memory implementation
 * used in this exercise can be swapped for a time-bucketed relational store (poller + SKIP LOCKED)
 * without touching the scheduler or dispatcher.
 */
public interface JobStore {

    /** Insert a job. Idempotent: if the key already exists the call is a no-op. */
    void save(NotificationJob job);

    Optional<NotificationJob> find(IdempotencyKey key);

    /** Scheduled jobs whose fire time is at or before {@code now}, ordered by fire time. */
    List<NotificationJob> findDue(Instant now);

    void markFired(IdempotencyKey key);

    void markCanceled(IdempotencyKey key, String reason);

    /**
     * Proactively delete still-scheduled future steps for a cart's journey (cancellation on
     * purchase / opt-out / resumed activity). Returns the number of jobs removed.
     */
    int deleteFutureJobs(String cartId, String journeyId, Instant asOf);
}
