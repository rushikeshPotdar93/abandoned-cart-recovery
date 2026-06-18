package com.rushikesh.cartrecovery.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartSummary;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class InMemoryJobStoreTest {

    private static final Instant ABANDONED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final CartSummary SUMMARY = new CartSummary("cart-1", 1, 1, 1000, List.of());

    private JobStore store;

    @BeforeEach
    void setUp() {
        store = new InMemoryJobStore();
    }

    private static IdempotencyKey key(String cartId, int step) {
        return new IdempotencyKey(cartId, "journey-1", step);
    }

    private NotificationJob job(String cartId, int step, Instant fireAt) {
        return NotificationJob.scheduled(key(cartId, step), fireAt, ABANDONED_AT, SUMMARY);
    }

    @Test
    void savesAndFindsByKey() {
        NotificationJob job = job("cart-1", 1, ABANDONED_AT.plus(Duration.ofMinutes(30)));

        store.save(job);

        assertEquals(job, store.find(key("cart-1", 1)).orElseThrow());
    }

    @Test
    void saveIsIdempotentAndDoesNotOverwriteAnExistingKey() {
        NotificationJob original = job("cart-1", 1, ABANDONED_AT.plus(Duration.ofMinutes(30)));
        store.save(original);

        store.save(job("cart-1", 1, ABANDONED_AT.plus(Duration.ofHours(99))));

        assertEquals(original, store.find(key("cart-1", 1)).orElseThrow());
    }

    @Test
    void findDueReturnsOnlyScheduledJobsAtOrBeforeNowSortedByFireAt() {
        store.save(job("cart-1", 1, ABANDONED_AT.plus(Duration.ofMinutes(30))));
        store.save(job("cart-1", 2, ABANDONED_AT.plus(Duration.ofHours(1))));
        store.save(job("cart-1", 3, ABANDONED_AT.plus(Duration.ofHours(24))));

        List<NotificationJob> due = store.findDue(ABANDONED_AT.plus(Duration.ofHours(1)));

        assertEquals(2, due.size());
        assertEquals(1, due.get(0).step());
        assertEquals(2, due.get(1).step());
    }

    @Test
    void firedAndCanceledJobsAreNotReturnedAsDue() {
        store.save(job("cart-1", 1, ABANDONED_AT.plus(Duration.ofMinutes(30))));
        store.save(job("cart-1", 2, ABANDONED_AT.plus(Duration.ofMinutes(30))));

        store.markFired(key("cart-1", 1));
        store.markCanceled(key("cart-1", 2), "PURCHASED");

        assertTrue(store.findDue(ABANDONED_AT.plus(Duration.ofHours(1))).isEmpty());
        assertEquals(JobStatus.FIRED, store.find(key("cart-1", 1)).orElseThrow().status());
        assertEquals("PURCHASED", store.find(key("cart-1", 2)).orElseThrow().cancelReason());
    }

    @Test
    void deleteFutureJobsRemovesOnlyScheduledFutureStepsForThatCartJourney() {
        store.save(job("cart-1", 1, ABANDONED_AT.plus(Duration.ofMinutes(30))));
        store.save(job("cart-1", 2, ABANDONED_AT.plus(Duration.ofHours(1))));
        store.save(job("cart-1", 3, ABANDONED_AT.plus(Duration.ofHours(24))));
        store.save(job("cart-2", 1, ABANDONED_AT.plus(Duration.ofHours(1))));
        // step 1 already fired -> must not be deleted
        store.markFired(key("cart-1", 1));

        Instant asOf = ABANDONED_AT.plus(Duration.ofMinutes(45));
        int deleted = store.deleteFutureJobs("cart-1", "journey-1", asOf);

        assertEquals(2, deleted);
        assertTrue(store.find(key("cart-1", 2)).isEmpty());
        assertTrue(store.find(key("cart-1", 3)).isEmpty());
        assertEquals(JobStatus.FIRED, store.find(key("cart-1", 1)).orElseThrow().status());
        assertFalse(store.find(key("cart-2", 1)).isEmpty(), "other carts untouched");
    }
}
