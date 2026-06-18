package com.rushikesh.cartrecovery.suppression;

/** Tracks recipients who have opted out of recovery notifications. */
@FunctionalInterface
public interface OptOutRegistry {

    boolean isOptedOut(String cartId);
}
