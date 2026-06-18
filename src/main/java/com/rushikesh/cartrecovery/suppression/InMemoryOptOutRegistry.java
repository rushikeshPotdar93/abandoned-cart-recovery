package com.rushikesh.cartrecovery.suppression;

import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Simple in-memory opt-out list. */
public final class InMemoryOptOutRegistry implements OptOutRegistry {

    private final Set<String> optedOut = ConcurrentHashMap.newKeySet();

    public void optOut(String cartId) {
        optedOut.add(Objects.requireNonNull(cartId, "cartId"));
    }

    @Override
    public boolean isOptedOut(String cartId) {
        return optedOut.contains(cartId);
    }
}
