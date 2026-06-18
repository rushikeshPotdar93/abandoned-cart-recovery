package com.rushikesh.cartrecovery.detection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.rushikesh.cartrecovery.cart.CartSummary;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class CartAbandonedTest {

    private static final Instant ABANDONED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant DETECTED_AT = ABANDONED_AT.plus(Duration.ofMinutes(30));
    private static final CartSummary SUMMARY =
            new CartSummary("cart-1", 0, 0, 0, List.of());

    @Test
    void detectionLatencyIsTheGapBetweenAbandonmentAndDetection() {
        CartAbandoned event = new CartAbandoned("cart-1", ABANDONED_AT, DETECTED_AT, 3, SUMMARY);

        assertEquals(Duration.ofMinutes(30), event.detectionLatency());
    }

    @Test
    void detectedAtCannotPrecedeAbandonedAt() {
        assertThrows(IllegalArgumentException.class,
                () -> new CartAbandoned("cart-1", DETECTED_AT, ABANDONED_AT, 1, SUMMARY));
    }

    @Test
    void rejectsBlankCartId() {
        assertThrows(IllegalArgumentException.class,
                () -> new CartAbandoned(" ", ABANDONED_AT, DETECTED_AT, 1, SUMMARY));
    }
}
