package com.rushikesh.cartrecovery.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartSummary;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class NotificationJobTest {

    private static final IdempotencyKey KEY = new IdempotencyKey("cart-1", "journey-1", 1);
    private static final Instant ABANDONED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant FIRE_AT = Instant.parse("2026-01-01T00:30:00Z");
    private static final CartSummary SUMMARY = new CartSummary("cart-1", 1, 1, 1000, List.of());

    @Test
    void newlyScheduledJobIsInScheduledStatus() {
        NotificationJob job = NotificationJob.scheduled(KEY, FIRE_AT, ABANDONED_AT, SUMMARY);

        assertEquals(JobStatus.SCHEDULED, job.status());
        assertTrue(job.isScheduled());
        assertEquals("cart-1", job.cartId());
    }

    @Test
    void firedReturnsACopyInFiredStatusLeavingOriginalUnchanged() {
        NotificationJob job = NotificationJob.scheduled(KEY, FIRE_AT, ABANDONED_AT, SUMMARY);

        NotificationJob fired = job.fired();

        assertEquals(JobStatus.FIRED, fired.status());
        assertEquals(JobStatus.SCHEDULED, job.status());
        assertFalse(fired.isScheduled());
    }

    @Test
    void canceledCarriesReason() {
        NotificationJob job = NotificationJob.scheduled(KEY, FIRE_AT, ABANDONED_AT, SUMMARY);

        NotificationJob canceled = job.canceled("PURCHASED");

        assertEquals(JobStatus.CANCELED, canceled.status());
        assertEquals("PURCHASED", canceled.cancelReason());
    }

    @Test
    void isDueWhenFireAtIsAtOrBeforeNow() {
        NotificationJob job = NotificationJob.scheduled(KEY, FIRE_AT, ABANDONED_AT, SUMMARY);

        assertFalse(job.isDue(FIRE_AT.minusSeconds(1)));
        assertTrue(job.isDue(FIRE_AT));
        assertTrue(job.isDue(FIRE_AT.plusSeconds(1)));
    }
}
