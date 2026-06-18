package com.rushikesh.cartrecovery.suppression;

/** Why a due notification was suppressed at trigger time. */
public enum SuppressionReason {
    PURCHASED,
    RESUMED_ACTIVITY,
    CART_EMPTY,
    OPTED_OUT,
    /** Cart state could not be read; bias toward not sending rather than risk stale send. */
    STATE_UNAVAILABLE
}
