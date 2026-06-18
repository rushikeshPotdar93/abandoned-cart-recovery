package com.rushikesh.cartrecovery.suppression;

import com.rushikesh.cartrecovery.cart.CartState;
import com.rushikesh.cartrecovery.scheduling.NotificationJob;
import java.util.Objects;

/** Inputs a suppression rule evaluates at trigger time: the due job and the fresh cart state. */
public record SuppressionContext(NotificationJob job, CartState cartState) {

    public SuppressionContext {
        Objects.requireNonNull(job, "job");
        Objects.requireNonNull(cartState, "cartState");
    }
}
