package com.rushikesh.cartrecovery.cart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartEvent.CheckoutStarted;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemAdded;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemRemoved;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemUpdated;
import com.rushikesh.cartrecovery.cart.CartEvent.PurchaseCompleted;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class CartTest {

    private static final String CART_ID = "cart-1";
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private static Instant at(long minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private static CartItem socks(int qty) {
        return new CartItem("SKU-SOCKS", "Wool Socks", qty, 1299);
    }

    @Test
    void newCartIsEmptyWithNoActivity() {
        Cart cart = new Cart(CART_ID);

        assertTrue(cart.isEmpty());
        assertEquals(0, cart.version());
        assertEquals(Optional.empty(), cart.lastActivityAt());
        assertFalse(cart.isPurchased());
    }

    @Test
    void addingItemsUpdatesContentsActivityAndVersion() {
        Cart cart = new Cart(CART_ID);

        cart.apply(new ItemAdded(CART_ID, at(0), socks(2)));

        assertFalse(cart.isEmpty());
        assertEquals(1, cart.items().size());
        assertEquals(2, cart.items().get("SKU-SOCKS").quantity());
        assertEquals(Optional.of(at(0)), cart.lastActivityAt());
        assertEquals(1, cart.version());
    }

    @Test
    void updatingQuantityReplacesIt() {
        Cart cart = new Cart(CART_ID);
        cart.apply(new ItemAdded(CART_ID, at(0), socks(2)));

        cart.apply(new ItemUpdated(CART_ID, at(1), "SKU-SOCKS", 5));

        assertEquals(5, cart.items().get("SKU-SOCKS").quantity());
        assertEquals(Optional.of(at(1)), cart.lastActivityAt());
    }

    @Test
    void updatingAMissingItemIsRejected() {
        Cart cart = new Cart(CART_ID);

        assertThrows(IllegalStateException.class,
                () -> cart.apply(new ItemUpdated(CART_ID, at(0), "SKU-GHOST", 3)));
    }

    @Test
    void removingAnItemDropsItFromTheCart() {
        Cart cart = new Cart(CART_ID);
        cart.apply(new ItemAdded(CART_ID, at(0), socks(2)));

        cart.apply(new ItemRemoved(CART_ID, at(1), "SKU-SOCKS"));

        assertTrue(cart.isEmpty());
    }

    @Test
    void removingAMissingItemIsIdempotentNoOp() {
        Cart cart = new Cart(CART_ID);

        cart.apply(new ItemRemoved(CART_ID, at(0), "SKU-GHOST"));

        assertTrue(cart.isEmpty());
        assertEquals(1, cart.version());
    }

    @Test
    void checkoutStartedIsTrackedAsActivity() {
        Cart cart = new Cart(CART_ID);
        cart.apply(new ItemAdded(CART_ID, at(0), socks(1)));

        cart.apply(new CheckoutStarted(CART_ID, at(5)));

        assertTrue(cart.isCheckoutStarted());
        assertEquals(Optional.of(at(5)), cart.lastActivityAt());
    }

    @Test
    void purchaseMarksCartAsPurchased() {
        Cart cart = new Cart(CART_ID);
        cart.apply(new ItemAdded(CART_ID, at(0), socks(1)));

        cart.apply(new PurchaseCompleted(CART_ID, at(10)));

        assertTrue(cart.isPurchased());
    }

    @Test
    void lastActivityOnlyMovesForwardSoStaleEventsAreIgnored() {
        Cart cart = new Cart(CART_ID);
        cart.apply(new ItemAdded(CART_ID, at(10), socks(1)));

        cart.apply(new ItemAdded(CART_ID, at(2), new CartItem("SKU-HAT", "Beanie", 1, 999)));

        assertEquals(Optional.of(at(10)), cart.lastActivityAt());
        assertEquals(2, cart.items().size());
    }

    @Test
    void rejectsEventForADifferentCart() {
        Cart cart = new Cart(CART_ID);

        assertThrows(IllegalArgumentException.class,
                () -> cart.apply(new ItemAdded("other-cart", at(0), socks(1))));
    }

    @Test
    void exposedItemsViewIsUnmodifiable() {
        Cart cart = new Cart(CART_ID);
        cart.apply(new ItemAdded(CART_ID, at(0), socks(1)));

        assertThrows(UnsupportedOperationException.class,
                () -> cart.items().clear());
    }

    @Test
    void summaryAggregatesQuantitiesAndAmounts() {
        Cart cart = Cart.from(CART_ID, List.of(
                new ItemAdded(CART_ID, at(0), socks(2)),
                new ItemAdded(CART_ID, at(1), new CartItem("SKU-HAT", "Beanie", 1, 999))));

        CartSummary summary = cart.summary();

        assertEquals(CART_ID, summary.cartId());
        assertEquals(3, summary.totalQuantity());
        assertEquals(2, summary.distinctItemCount());
        assertEquals(2 * 1299 + 999, summary.totalAmountCents());
        assertEquals(2, summary.items().size());
    }

    @Test
    void replayBuildsTheSameStateAsSequentialApply() {
        List<CartEvent> events = List.of(
                new ItemAdded(CART_ID, at(0), socks(1)),
                new ItemUpdated(CART_ID, at(1), "SKU-SOCKS", 3),
                new CheckoutStarted(CART_ID, at(2)));

        Cart cart = Cart.from(CART_ID, events);

        assertEquals(3, cart.items().get("SKU-SOCKS").quantity());
        assertTrue(cart.isCheckoutStarted());
        assertEquals(3, cart.version());
    }
}
