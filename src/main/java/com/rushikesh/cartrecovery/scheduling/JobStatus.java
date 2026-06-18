package com.rushikesh.cartrecovery.scheduling;

/** Lifecycle of a scheduled notification job. */
public enum JobStatus {
    /** Persisted and waiting for its fire time. */
    SCHEDULED,
    /** Successfully published to a channel (set only after publish succeeds). */
    FIRED,
    /** Suppressed at trigger time (e.g. purchase, opt-out, resumed activity). */
    CANCELED
}
