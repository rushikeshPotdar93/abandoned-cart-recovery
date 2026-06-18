package com.rushikesh.cartrecovery.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartSummary;
import com.rushikesh.cartrecovery.detection.CartAbandoned;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class NotificationSchedulerTest {

    private static final String CART_ID = "cart-1";
    private static final Instant ABANDONED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant DETECTED_AT = ABANDONED_AT.plus(Duration.ofMinutes(30));
    private static final CartSummary SUMMARY = new CartSummary(CART_ID, 2, 1, 2598, List.of());

    private JobStore store;
    private NotificationScheduler scheduler;

    @BeforeEach
    void setUp() {
        store = new InMemoryJobStore();
        scheduler = new NotificationScheduler(JourneyConfig.defaults(), store);
    }

    private static CartAbandoned abandoned() {
        return new CartAbandoned(CART_ID, ABANDONED_AT, DETECTED_AT, 3, SUMMARY);
    }

    @Test
    void schedulesOneJobPerJourneyStep() {
        List<NotificationJob> jobs = scheduler.schedule(abandoned());

        assertEquals(3, jobs.size());
    }

    @Test
    void fireAtIsAbandonedAtPlusOffsetNotDetectedAtPlusOffset() {
        scheduler.schedule(abandoned());

        NotificationJob step1 =
                store.find(new IdempotencyKey(CART_ID, "abandoned-cart-default", 1)).orElseThrow();

        // abandonedAt + 30m == 00:30, NOT detectedAt(00:30) + 30m == 01:00
        assertEquals(ABANDONED_AT.plus(Duration.ofMinutes(30)), step1.fireAt());
    }

    @Test
    void attachesCartSummaryPayloadToEachJob() {
        scheduler.schedule(abandoned());

        NotificationJob step1 =
                store.find(new IdempotencyKey(CART_ID, "abandoned-cart-default", 1)).orElseThrow();
        assertEquals(SUMMARY, step1.payload());
    }

    @Test
    void reschedulingTheSameAbandonmentIsIdempotent() {
        scheduler.schedule(abandoned());
        List<NotificationJob> second = scheduler.schedule(abandoned());

        assertTrue(second.isEmpty(), "no duplicate jobs for already-scheduled steps");
        assertEquals(3, store.findDue(ABANDONED_AT.plus(Duration.ofDays(2))).size());
    }

    @Test
    void cancelJourneyDeletesFutureScheduledJobs() {
        scheduler.schedule(abandoned());

        scheduler.cancelJourney(CART_ID, ABANDONED_AT);

        assertTrue(store.findDue(ABANDONED_AT.plus(Duration.ofDays(2))).isEmpty());
    }
}
