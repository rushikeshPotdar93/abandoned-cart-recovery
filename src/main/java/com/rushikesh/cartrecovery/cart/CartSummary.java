package com.rushikesh.cartrecovery.cart;

import java.util.List;

/**
 * Immutable snapshot of a cart's contents used as the personalization payload attached to
 * scheduled notification jobs. Captures just enough to render a recovery message.
 */
public record CartSummary(
        String cartId,
        int totalQuantity,
        int distinctItemCount,
        long totalAmountCents,
        List<CartItem> items) {

    public CartSummary {
        items = List.copyOf(items);
    }
}
