package com.rushikesh.cartrecovery.cart;

import java.util.Optional;

/**
 * Source of the authoritative cart state at dispatch time. In production this is a consistent read
 * against the Cart Service; the dispatcher depends on this seam rather than on any local cache so
 * it never sends on stale data (README §8 "stale cart data").
 */
@FunctionalInterface
public interface CartStateProvider {

    Optional<CartState> stateOf(String cartId);
}
