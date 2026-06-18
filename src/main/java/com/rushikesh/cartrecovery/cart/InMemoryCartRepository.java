package com.rushikesh.cartrecovery.cart;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * In-memory stand-in for the Cart Service: the source of truth for cart contents/state. Events are
 * applied here to keep state current, and {@link #stateOf} provides the consistent read the
 * dispatcher performs before sending.
 *
 * <p>Not thread-safe.
 */
public final class InMemoryCartRepository implements CartStateProvider {

    private final Map<String, Cart> carts = new HashMap<>();

    public void apply(CartEvent event) {
        Objects.requireNonNull(event, "event");
        carts.computeIfAbsent(event.cartId(), Cart::new).apply(event);
    }

    public Optional<Cart> find(String cartId) {
        return Optional.ofNullable(carts.get(cartId));
    }

    @Override
    public Optional<CartState> stateOf(String cartId) {
        return find(cartId).map(Cart::state);
    }
}
