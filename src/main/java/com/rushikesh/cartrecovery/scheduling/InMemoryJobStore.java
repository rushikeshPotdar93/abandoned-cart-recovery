package com.rushikesh.cartrecovery.scheduling;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

/**
 * In-memory {@link JobStore} that mirrors the production "time-indexed / timestamp-bucketed" design
 * (README §10.1): jobs are grouped into fixed time buckets keyed by fire time, so {@link #findDue}
 * reads only the buckets up to "now" instead of scanning the whole table. The bucket index is keyed
 * by time — never by {@code cartId} — to avoid scatter-gather on time-range queries.
 *
 * <p>Not thread-safe; a real implementation would lease rows with {@code SELECT ... FOR UPDATE
 * SKIP LOCKED}.
 */
public final class InMemoryJobStore implements JobStore {

    private static final Duration DEFAULT_BUCKET = Duration.ofMinutes(1);

    private final Duration bucketSize;
    private final Map<IdempotencyKey, NotificationJob> jobsByKey = new LinkedHashMap<>();
    private final NavigableMap<Instant, Set<IdempotencyKey>> buckets = new TreeMap<>();

    public InMemoryJobStore() {
        this(DEFAULT_BUCKET);
    }

    public InMemoryJobStore(Duration bucketSize) {
        this.bucketSize = Objects.requireNonNull(bucketSize, "bucketSize");
        if (bucketSize.isNegative() || bucketSize.isZero()) {
            throw new IllegalArgumentException("bucketSize must be positive");
        }
    }

    @Override
    public void save(NotificationJob job) {
        Objects.requireNonNull(job, "job");
        if (jobsByKey.containsKey(job.key())) {
            return;
        }
        jobsByKey.put(job.key(), job);
        buckets.computeIfAbsent(bucketOf(job.fireAt()), b -> new LinkedHashSet<>()).add(job.key());
    }

    @Override
    public Optional<NotificationJob> find(IdempotencyKey key) {
        return Optional.ofNullable(jobsByKey.get(key));
    }

    @Override
    public List<NotificationJob> findDue(Instant now) {
        List<NotificationJob> due = new ArrayList<>();
        // headMap(inclusive) limits the scan to buckets that can contain due jobs.
        for (Set<IdempotencyKey> keys : buckets.headMap(bucketOf(now), true).values()) {
            for (IdempotencyKey key : keys) {
                NotificationJob job = jobsByKey.get(key);
                if (job != null && job.isScheduled() && job.isDue(now)) {
                    due.add(job);
                }
            }
        }
        due.sort(Comparator.comparing(NotificationJob::fireAt).thenComparingInt(NotificationJob::step));
        return due;
    }

    @Override
    public void markFired(IdempotencyKey key) {
        updateStatus(key, NotificationJob::fired);
    }

    @Override
    public void markCanceled(IdempotencyKey key, String reason) {
        updateStatus(key, job -> job.canceled(reason));
    }

    @Override
    public int deleteFutureJobs(String cartId, String journeyId, Instant asOf) {
        List<IdempotencyKey> toRemove = new ArrayList<>();
        for (NotificationJob job : jobsByKey.values()) {
            if (job.isScheduled()
                    && job.cartId().equals(cartId)
                    && job.journeyId().equals(journeyId)
                    && job.fireAt().isAfter(asOf)) {
                toRemove.add(job.key());
            }
        }
        for (IdempotencyKey key : toRemove) {
            NotificationJob removed = jobsByKey.remove(key);
            removeFromBucket(removed);
        }
        return toRemove.size();
    }

    private void updateStatus(
            IdempotencyKey key, java.util.function.UnaryOperator<NotificationJob> transition) {
        NotificationJob current = jobsByKey.get(key);
        if (current != null) {
            jobsByKey.put(key, transition.apply(current));
        }
    }

    private void removeFromBucket(NotificationJob job) {
        if (job == null) {
            return;
        }
        Instant bucket = bucketOf(job.fireAt());
        Set<IdempotencyKey> keys = buckets.get(bucket);
        if (keys != null) {
            keys.remove(job.key());
            if (keys.isEmpty()) {
                buckets.remove(bucket);
            }
        }
    }

    private Instant bucketOf(Instant instant) {
        long bucketMillis = bucketSize.toMillis();
        long floored = Math.floorDiv(instant.toEpochMilli(), bucketMillis) * bucketMillis;
        return Instant.ofEpochMilli(floored);
    }
}
