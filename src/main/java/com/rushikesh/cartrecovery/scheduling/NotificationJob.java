package com.rushikesh.cartrecovery.scheduling;

import com.rushikesh.cartrecovery.cart.CartSummary;
import java.time.Instant;
import java.util.Objects;

/**
 * A persisted, scheduled notification for one journey step.
 *
 * <p>Immutable: status transitions return new instances so the {@link JobStore} can swap the stored
 * record atomically. The job deliberately stores no channel/variant — that is resolved at trigger
 * time so experiments can be flipped without rescheduling (README §9). {@code abandonedAt} is kept
 * as the scheduling reference, used by trigger-time suppression to detect resumed activity.
 */
public record NotificationJob(
        IdempotencyKey key,
        Instant fireAt,
        Instant abandonedAt,
        CartSummary payload,
        JobStatus status,
        String cancelReason) {

    public NotificationJob {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(fireAt, "fireAt");
        Objects.requireNonNull(abandonedAt, "abandonedAt");
        Objects.requireNonNull(payload, "payload");
        Objects.requireNonNull(status, "status");
    }

    public static NotificationJob scheduled(
            IdempotencyKey key, Instant fireAt, Instant abandonedAt, CartSummary payload) {
        return new NotificationJob(key, fireAt, abandonedAt, payload, JobStatus.SCHEDULED, null);
    }

    public NotificationJob fired() {
        return new NotificationJob(key, fireAt, abandonedAt, payload, JobStatus.FIRED, null);
    }

    public NotificationJob canceled(String reason) {
        return new NotificationJob(key, fireAt, abandonedAt, payload, JobStatus.CANCELED, reason);
    }

    public boolean isScheduled() {
        return status == JobStatus.SCHEDULED;
    }

    public boolean isDue(Instant now) {
        return !fireAt.isAfter(now);
    }

    public String cartId() {
        return key.cartId();
    }

    public String journeyId() {
        return key.journeyId();
    }

    public int step() {
        return key.step();
    }
}
