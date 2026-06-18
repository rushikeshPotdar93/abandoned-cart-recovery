package com.rushikesh.cartrecovery.detection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartEvent.ItemAdded;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemRemoved;
import com.rushikesh.cartrecovery.cart.CartEvent.PurchaseCompleted;
import com.rushikesh.cartrecovery.cart.CartItem;
import com.rushikesh.cartrecovery.time.FakeClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AbandonmentDetectorTest {

    private static final String CART_ID = "cart-1";
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private FakeClock clock;
    private AbandonmentDetector detector;

    @BeforeEach
    void setUp() {
        clock = new FakeClock(T0);
        detector = new AbandonmentDetector(AbandonmentPolicy.ofInactivityMinutes(30), clock);
    }

    private static Instant at(long minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private static ItemAdded add(long minute, String sku) {
        return new ItemAdded(CART_ID, at(minute), new CartItem(sku, "Item " + sku, 1, 1000));
    }

    @Test
    void emitsNothingBeforeTheInactivityThreshold() {
        detector.onEvent(add(0, "SKU-1"));
        clock.advanceTo(at(29));

        assertTrue(detector.detect().isEmpty());
    }

    @Test
    void emitsCartAbandonedOnceThresholdIsReached() {
        detector.onEvent(add(0, "SKU-1"));
        clock.advanceTo(at(30));

        List<CartAbandoned> abandoned = detector.detect();

        assertEquals(1, abandoned.size());
        CartAbandoned event = abandoned.get(0);
        assertEquals(CART_ID, event.cartId());
        assertEquals(at(0), event.abandonedAt());
        assertEquals(at(30), event.detectedAt());
    }

    @Test
    void abandonedAtIsLastActivityNotDetectionTimeSoDelayDoesNotCompound() {
        detector.onEvent(add(0, "SKU-1"));
        // Detector polls late (e.g. backlog) at T+50 rather than exactly at T+30.
        clock.advanceTo(at(50));

        CartAbandoned event = detector.detect().get(0);

        assertEquals(at(0), event.abandonedAt());
        assertEquals(Duration.ofMinutes(50), event.detectionLatency());
    }

    @Test
    void rapidEditsCoalesceSoTimerIsMeasuredFromTheLastEdit() {
        detector.onEvent(add(0, "SKU-1"));
        detector.onEvent(add(5, "SKU-2"));
        detector.onEvent(add(9, "SKU-3"));

        clock.advanceTo(at(35));
        assertTrue(detector.detect().isEmpty(), "only 26 min since last edit at T+9");

        clock.advanceTo(at(39));
        CartAbandoned event = detector.detect().get(0);
        assertEquals(at(9), event.abandonedAt());
    }

    @Test
    void doesNotReemitForTheSameAbandonment() {
        detector.onEvent(add(0, "SKU-1"));
        clock.advanceTo(at(30));

        assertEquals(1, detector.detect().size());
        assertTrue(detector.detect().isEmpty(), "second poll must not re-emit");
    }

    @Test
    void purchasedCartIsNeverAbandoned() {
        detector.onEvent(add(0, "SKU-1"));
        detector.onEvent(new PurchaseCompleted(CART_ID, at(5)));
        clock.advanceTo(at(60));

        assertTrue(detector.detect().isEmpty());
    }

    @Test
    void emptiedCartIsNotAbandoned() {
        detector.onEvent(add(0, "SKU-1"));
        detector.onEvent(new ItemRemoved(CART_ID, at(2), "SKU-1"));
        clock.advanceTo(at(60));

        assertTrue(detector.detect().isEmpty());
    }

    @Test
    void reAbandonmentEmitsAgainAfterUserReturns() {
        detector.onEvent(add(0, "SKU-1"));
        clock.advanceTo(at(30));
        assertEquals(1, detector.detect().size());

        // user comes back and edits, then goes quiet again
        detector.onEvent(add(40, "SKU-2"));
        clock.advanceTo(at(69));
        assertTrue(detector.detect().isEmpty(), "only 29 min since return");

        clock.advanceTo(at(70));
        CartAbandoned second = detector.detect().get(0);
        assertEquals(at(40), second.abandonedAt());
    }

    @Test
    void tracksMultipleCartsIndependently() {
        detector.onEvent(new ItemAdded("cart-A", at(0), new CartItem("S", "n", 1, 100)));
        detector.onEvent(new ItemAdded("cart-B", at(20), new CartItem("S", "n", 1, 100)));

        clock.advanceTo(at(35));
        List<CartAbandoned> abandoned = detector.detect();

        assertEquals(1, abandoned.size());
        assertEquals("cart-A", abandoned.get(0).cartId());
    }

    @Test
    void abandonedEventCarriesCartSummaryForPersonalization() {
        detector.onEvent(new ItemAdded(CART_ID, at(0), new CartItem("SKU-1", "Socks", 2, 1299)));
        clock.advanceTo(at(30));

        CartAbandoned event = detector.detect().get(0);

        assertEquals(2, event.summary().totalQuantity());
        assertEquals(2 * 1299, event.summary().totalAmountCents());
    }
}
