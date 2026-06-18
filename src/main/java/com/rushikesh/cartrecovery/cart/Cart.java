package com.rushikesh.cartrecovery.cart;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;

import com.rushikesh.cartrecovery.cart.CartEvent.CheckoutStarted;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemAdded;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemRemoved;
import com.rushikesh.cartrecovery.cart.CartEvent.ItemUpdated;
import com.rushikesh.cartrecovery.cart.CartEvent.PurchaseCompleted;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Aggregate root for a single cart. State is derived by applying {@link CartEvent}s in arrival
 * order; abandonment itself is intentionally <em>not</em> stored here (it is computed downstream
 * from {@link #lastActivityAt()} + inactivity threshold + absence of purchase).
 *
 * <p>{@code lastActivityAt} only ever moves forward, so duplicate or out-of-order events cannot
 * rewind the inactivity clock.
 */
public final class Cart {

    private final String cartId;
    private final Map<String, CartItem> items = new LinkedHashMap<>();
    private Instant lastActivityAt;
    private boolean checkoutStarted;
    private boolean purchased;
    private long version;

    public Cart(String cartId) {
        this.cartId = requireNonBlank(cartId, "cartId");
    }

    /** Rebuild a cart by replaying events in order. */
    public static Cart from(String cartId, List<CartEvent> events) {
        Cart cart = new Cart(cartId);
        events.forEach(cart::apply);
        return cart;
    }

    public void apply(CartEvent event) {
        Objects.requireNonNull(event, "event");
        if (!cartId.equals(event.cartId())) {
            throw new IllegalArgumentException(
                    "Event for cart " + event.cartId() + " applied to cart " + cartId);
        }

        switch (event) {
            case ItemAdded e -> items.put(e.item().productId(), e.item());
            case ItemUpdated e -> updateQuantity(e.productId(), e.quantity());
            case ItemRemoved e -> items.remove(e.productId());
            case CheckoutStarted e -> checkoutStarted = true;
            case PurchaseCompleted e -> purchased = true;
        }

        advanceActivity(event.occurredAt());
        version++;
    }

    private void updateQuantity(String productId, int quantity) {
        CartItem existing = items.get(productId);
        if (existing == null) {
            throw new IllegalStateException("Cannot update quantity of unknown item " + productId);
        }
        items.put(productId, existing.withQuantity(quantity));
    }

    private void advanceActivity(Instant occurredAt) {
        if (lastActivityAt == null || occurredAt.isAfter(lastActivityAt)) {
            lastActivityAt = occurredAt;
        }
    }

    /** Snapshot of the fields needed for trigger-time suppression decisions. */
    public CartState state() {
        return new CartState(cartId, purchased, isEmpty(), lastActivityAt);
    }

    public CartSummary summary() {
        int totalQuantity = items.values().stream().mapToInt(CartItem::quantity).sum();
        long totalAmount = items.values().stream().mapToLong(CartItem::lineTotalCents).sum();
        return new CartSummary(
                cartId, totalQuantity, items.size(), totalAmount, List.copyOf(items.values()));
    }

    public String cartId() {
        return cartId;
    }

    public Map<String, CartItem> items() {
        return Collections.unmodifiableMap(items);
    }

    public Optional<Instant> lastActivityAt() {
        return Optional.ofNullable(lastActivityAt);
    }

    public boolean isCheckoutStarted() {
        return checkoutStarted;
    }

    public boolean isPurchased() {
        return purchased;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public long version() {
        return version;
    }
}
