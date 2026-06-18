package com.rushikesh.cartrecovery.pipeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartEvent.ItemAdded;
import com.rushikesh.cartrecovery.cart.CartEvent.PurchaseCompleted;
import com.rushikesh.cartrecovery.cart.CartItem;
import com.rushikesh.cartrecovery.channel.EmailChannel;
import com.rushikesh.cartrecovery.detection.CartAbandoned;
import com.rushikesh.cartrecovery.dispatch.DispatchReport;
import com.rushikesh.cartrecovery.scheduling.IdempotencyKey;
import com.rushikesh.cartrecovery.scheduling.JobStatus;
import com.rushikesh.cartrecovery.suppression.InMemoryOptOutRegistry;
import com.rushikesh.cartrecovery.time.FakeClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * End-to-end fake-clock verifier (README §13): drives the full detect -> schedule -> dispatch flow
 * by fast-forwarding time and asserting which notifications fire or are suppressed.
 */
class RecoveryPipelineVerifierTest {

    private static final String CART_ID = "cart-1";
    private static final String JOURNEY = "abandoned-cart-default";
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private FakeClock clock;
    private EmailChannel email;
    private InMemoryOptOutRegistry optOut;
    private RecoveryPipeline pipeline;

    @BeforeEach
    void setUp() {
        clock = new FakeClock(T0);
        email = new EmailChannel();
        optOut = new InMemoryOptOutRegistry();
        pipeline = RecoveryPipeline.withDefaults(clock, List.of(email), optOut);
    }

    private static Instant at(long minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private void addItem(long minute, String sku) {
        pipeline.feed(new ItemAdded(CART_ID, at(minute), new CartItem(sku, "Item " + sku, 1, 1500)));
    }

    private JobStatus statusOf(int step) {
        return pipeline.jobStore()
                .find(new IdempotencyKey(CART_ID, JOURNEY, step))
                .orElseThrow()
                .status();
    }

    @Test
    void fullJourneyFiresAllThreeStepsAtTheirOffsets() {
        addItem(0, "SKU-1");

        clock.advanceTo(at(30));
        List<CartAbandoned> abandoned = pipeline.detectAndSchedule();
        assertEquals(1, abandoned.size());
        assertEquals(T0, abandoned.get(0).abandonedAt());

        // step 1 (offset 30m) is due at detection time
        assertEquals(1, pipeline.dispatch().fired().size());

        clock.advanceTo(at(60));
        assertEquals(1, pipeline.dispatch().fired().size());

        clock.advanceTo(at(24 * 60));
        assertEquals(1, pipeline.dispatch().fired().size());

        assertEquals(3, email.published().size());
        assertEquals(JobStatus.FIRED, statusOf(1));
        assertEquals(JobStatus.FIRED, statusOf(2));
        assertEquals(JobStatus.FIRED, statusOf(3));
    }

    @Test
    void fireTimesAreComputedFromAbandonmentNotDetectionEvenWhenDetectionIsLate() {
        addItem(0, "SKU-1");

        // Detector polls late at T+50 (e.g. backlog), well past the 30-min threshold.
        clock.advanceTo(at(50));
        pipeline.detectAndSchedule();

        Instant step1FireAt = pipeline.jobStore()
                .find(new IdempotencyKey(CART_ID, JOURNEY, 1))
                .orElseThrow()
                .fireAt();
        // 00:30 (= abandonedAt T0 + 30m), NOT 01:20 (detectedAt + 30m)
        assertEquals(at(30), step1FireAt);

        // Because it is already overdue, the first message fires immediately, not at T+80.
        assertEquals(1, pipeline.dispatch().fired().size());
    }

    @Test
    void purchaseMidJourneySuppressesRemainingSteps() {
        addItem(0, "SKU-1");
        clock.advanceTo(at(30));
        pipeline.detectAndSchedule();
        assertEquals(1, pipeline.dispatch().fired().size());

        pipeline.feed(new PurchaseCompleted(CART_ID, at(35)));

        clock.advanceTo(at(60));
        DispatchReport afterPurchase = pipeline.dispatch();
        assertEquals(1, afterPurchase.canceled().size());
        assertEquals("PURCHASED", afterPurchase.canceled().get(0).cancelReason());

        clock.advanceTo(at(24 * 60));
        assertEquals("PURCHASED", pipeline.dispatch().canceled().get(0).cancelReason());

        assertEquals(1, email.published().size());
        assertEquals(JobStatus.FIRED, statusOf(1));
        assertEquals(JobStatus.CANCELED, statusOf(2));
        assertEquals(JobStatus.CANCELED, statusOf(3));
    }

    @Test
    void proactiveCancellationDeletesFutureStepsOnPurchase() {
        addItem(0, "SKU-1");
        clock.advanceTo(at(30));
        pipeline.detectAndSchedule();
        pipeline.dispatch(); // step 1 fires

        pipeline.feed(new PurchaseCompleted(CART_ID, at(35)));
        int deleted = pipeline.cancelJourney(CART_ID);

        assertEquals(2, deleted);
        clock.advanceTo(at(24 * 60));
        assertEquals(0, pipeline.dispatch().totalProcessed(), "no jobs remain to process");
    }

    @Test
    void resumedActivitySuppressesLaterSteps() {
        addItem(0, "SKU-1");
        clock.advanceTo(at(30));
        pipeline.detectAndSchedule();
        assertEquals(1, pipeline.dispatch().fired().size()); // step 1 before resume

        // user returns and edits the cart
        addItem(40, "SKU-2");

        clock.advanceTo(at(60));
        DispatchReport report = pipeline.dispatch();
        assertEquals(1, report.canceled().size());
        assertEquals("RESUMED_ACTIVITY", report.canceled().get(0).cancelReason());
    }

    @Test
    void optedOutRecipientGetsNoNotifications() {
        addItem(0, "SKU-1");
        optOut.optOut(CART_ID);

        clock.advanceTo(at(30));
        pipeline.detectAndSchedule();
        DispatchReport report = pipeline.dispatch();

        assertEquals(1, report.canceled().size());
        assertEquals("OPTED_OUT", report.canceled().get(0).cancelReason());
        assertTrue(email.published().isEmpty());
    }
}
