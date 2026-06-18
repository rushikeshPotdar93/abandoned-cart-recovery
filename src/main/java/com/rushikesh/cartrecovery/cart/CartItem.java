package com.rushikesh.cartrecovery.cart;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;
import static com.rushikesh.cartrecovery.common.Preconditions.requireNonNegative;
import static com.rushikesh.cartrecovery.common.Preconditions.requirePositive;

/**
 * Immutable line item in a cart. Money is held as integer cents to avoid floating-point rounding.
 */
public record CartItem(String productId, String name, int quantity, long unitPriceCents) {

    public CartItem {
        requireNonBlank(productId, "productId");
        requireNonBlank(name, "name");
        requirePositive(quantity, "quantity");
        requireNonNegative(unitPriceCents, "unitPriceCents");
    }

    public long lineTotalCents() {
        return unitPriceCents * quantity;
    }

    public CartItem withQuantity(int newQuantity) {
        return new CartItem(productId, name, newQuantity, unitPriceCents);
    }
}
