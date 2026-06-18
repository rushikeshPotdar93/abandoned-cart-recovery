package com.rushikesh.cartrecovery.cart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.rushikesh.cartrecovery.cart.CartEvent.CheckoutStarted;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemAdded;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemRemoved;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemUpdated;
import com.rushikesh.cartrecovery.cart.CartEvent.PurchaseCompleted;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CartEventTest {

    private static final Instant T = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void everyEventExposesCartIdAndTimestamp() {
        CartEvent event = new CheckoutStarted("cart-1", T);

        assertEquals("cart-1", event.cartId());
        assertEquals(T, event.occurredAt());
    }

    @Test
    void itemAddedCarriesTheItem() {
        CartItem item = new CartItem("SKU-1", "Wool Socks", 1, 1299);

        ItemAdded event = new ItemAdded("cart-1", T, item);

        assertEquals(item, event.item());
    }

    @Test
    void itemUpdatedCarriesProductAndQuantity() {
        ItemUpdated event = new ItemUpdated("cart-1", T, "SKU-1", 4);

        assertEquals("SKU-1", event.productId());
        assertEquals(4, event.quantity());
    }

    @Test
    void itemRemovedCarriesProduct() {
        ItemRemoved event = new ItemRemoved("cart-1", T, "SKU-1");

        assertEquals("SKU-1", event.productId());
    }

    @Test
    void rejectsBlankCartId() {
        assertThrows(IllegalArgumentException.class, () -> new CheckoutStarted(" ", T));
    }

    @Test
    void rejectsNullTimestamp() {
        assertThrows(NullPointerException.class, () -> new PurchaseCompleted("cart-1", null));
    }

    @Test
    void itemUpdatedRejectsNonPositiveQuantity() {
        assertThrows(IllegalArgumentException.class,
                () -> new ItemUpdated("cart-1", T, "SKU-1", 0));
    }

    @Test
    void itemAddedRejectsNullItem() {
        assertThrows(NullPointerException.class, () -> new ItemAdded("cart-1", T, null));
    }
}
