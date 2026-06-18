package com.rushikesh.cartrecovery.cart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class CartItemTest {

    @Test
    void lineTotalIsUnitPriceTimesQuantity() {
        CartItem item = new CartItem("SKU-1", "Wool Socks", 3, 1299);

        assertEquals(3897, item.lineTotalCents());
    }

    @Test
    void withQuantityReturnsACopyAndLeavesOriginalUnchanged() {
        CartItem original = new CartItem("SKU-1", "Wool Socks", 1, 1299);

        CartItem updated = original.withQuantity(5);

        assertEquals(1, original.quantity());
        assertEquals(5, updated.quantity());
        assertNotSame(original, updated);
    }

    @Test
    void rejectsBlankProductId() {
        assertThrows(IllegalArgumentException.class,
                () -> new CartItem(" ", "Wool Socks", 1, 1299));
    }

    @Test
    void rejectsBlankName() {
        assertThrows(IllegalArgumentException.class,
                () -> new CartItem("SKU-1", "", 1, 1299));
    }

    @Test
    void rejectsNonPositiveQuantity() {
        assertThrows(IllegalArgumentException.class,
                () -> new CartItem("SKU-1", "Wool Socks", 0, 1299));
    }

    @Test
    void rejectsNegativePrice() {
        assertThrows(IllegalArgumentException.class,
                () -> new CartItem("SKU-1", "Wool Socks", 1, -1));
    }
}
