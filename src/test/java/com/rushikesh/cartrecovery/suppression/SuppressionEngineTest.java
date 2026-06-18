package com.rushikesh.cartrecovery.suppression;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartState;
import com.rushikesh.cartrecovery.cart.CartSummary;
import com.rushikesh.cartrecovery.scheduling.IdempotencyKey;
import com.rushikesh.cartrecovery.scheduling.NotificationJob;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SuppressionEngineTest {

    private static final String CART_ID = "cart-1";
    private static final Instant ABANDONED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final CartSummary SUMMARY = new CartSummary(CART_ID, 1, 1, 1000, List.of());

    private InMemoryOptOutRegistry optOut;
    private SuppressionEngine engine;

    @BeforeEach
    void setUp() {
        optOut = new InMemoryOptOutRegistry();
        engine = SuppressionEngine.standard(optOut);
    }

    private static NotificationJob job() {
        return NotificationJob.scheduled(
                new IdempotencyKey(CART_ID, "journey-1", 1),
                ABANDONED_AT.plus(Duration.ofMinutes(30)),
                ABANDONED_AT,
                SUMMARY);
    }

    private static SuppressionContext context(CartState state) {
        return new SuppressionContext(job(), state);
    }

    @Test
    void allowsWhenCartIsStillAbandonedAndActive() {
        CartState state = new CartState(CART_ID, false, false, ABANDONED_AT);

        assertTrue(engine.firstSuppression(context(state)).isEmpty());
    }

    @Test
    void suppressesOnPurchase() {
        CartState state = new CartState(CART_ID, true, false, ABANDONED_AT);

        assertEquals(Optional.of(SuppressionReason.PURCHASED), engine.firstSuppression(context(state)));
    }

    @Test
    void suppressesWhenCartEmptied() {
        CartState state = new CartState(CART_ID, false, true, ABANDONED_AT);

        assertEquals(Optional.of(SuppressionReason.CART_EMPTY),
                engine.firstSuppression(context(state)));
    }

    @Test
    void suppressesWhenUserResumedActivityAfterAbandonment() {
        CartState state =
                new CartState(CART_ID, false, false, ABANDONED_AT.plus(Duration.ofMinutes(5)));

        assertEquals(Optional.of(SuppressionReason.RESUMED_ACTIVITY),
                engine.firstSuppression(context(state)));
    }

    @Test
    void suppressesWhenOptedOut() {
        optOut.optOut(CART_ID);
        CartState state = new CartState(CART_ID, false, false, ABANDONED_AT);

        assertEquals(Optional.of(SuppressionReason.OPTED_OUT),
                engine.firstSuppression(context(state)));
    }

    @Test
    void purchaseTakesPrecedenceOverLaterRules() {
        optOut.optOut(CART_ID);
        CartState state = new CartState(CART_ID, true, true, ABANDONED_AT.plus(Duration.ofMinutes(5)));

        assertEquals(Optional.of(SuppressionReason.PURCHASED),
                engine.firstSuppression(context(state)));
    }
}
