package com.rushikesh.cartrecovery.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class IdempotencyKeyTest {

    @Test
    void sameTupleIsEqualAndHashesEqually() {
        IdempotencyKey a = new IdempotencyKey("cart-1", "journey-1", 1);
        IdempotencyKey b = new IdempotencyKey("cart-1", "journey-1", 1);

        assertEquals(a, b);
        assertEquals(a.hashCode(), b.hashCode());
    }

    @Test
    void differentStepIsNotEqual() {
        IdempotencyKey a = new IdempotencyKey("cart-1", "journey-1", 1);
        IdempotencyKey b = new IdempotencyKey("cart-1", "journey-1", 2);

        assertNotEquals(a, b);
    }

    @Test
    void rendersAStableStringForm() {
        assertEquals("cart-1:journey-1:2",
                new IdempotencyKey("cart-1", "journey-1", 2).asString());
    }

    @Test
    void rejectsBlankCartId() {
        assertThrows(IllegalArgumentException.class,
                () -> new IdempotencyKey(" ", "journey-1", 1));
    }

    @Test
    void rejectsNonPositiveStep() {
        assertThrows(IllegalArgumentException.class,
                () -> new IdempotencyKey("cart-1", "journey-1", 0));
    }
}
