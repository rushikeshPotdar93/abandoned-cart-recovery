package com.rushikesh.cartrecovery.cart;

import static com.rushikesh.cartrecovery.common.Preconditions.requireNonBlank;
import static com.rushikesh.cartrecovery.common.Preconditions.requirePositive;

import java.time.Instant;
import java.util.Objects;

/**
 * A fact about something that happened to a cart. Modelled as a sealed hierarchy so consumers can
 * switch exhaustively over the concrete event types with compile-time completeness checks, and so
 * each event only carries the payload it actually needs.
 */
public sealed interface CartEvent {

    String cartId();

    Instant occurredAt();

    record ItemAdded(String cartId, Instant occurredAt, CartItem item) implements CartEvent {
        public ItemAdded {
            requireNonBlank(cartId, "cartId");
            Objects.requireNonNull(occurredAt, "occurredAt");
            Objects.requireNonNull(item, "item");
        }
    }

    record ItemUpdated(String cartId, Instant occurredAt, String productId, int quantity)
            implements CartEvent {
        public ItemUpdated {
            requireNonBlank(cartId, "cartId");
            Objects.requireNonNull(occurredAt, "occurredAt");
            requireNonBlank(productId, "productId");
            requirePositive(quantity, "quantity");
        }
    }

    record ItemRemoved(String cartId, Instant occurredAt, String productId) implements CartEvent {
        public ItemRemoved {
            requireNonBlank(cartId, "cartId");
            Objects.requireNonNull(occurredAt, "occurredAt");
            requireNonBlank(productId, "productId");
        }
    }

    record CheckoutStarted(String cartId, Instant occurredAt) implements CartEvent {
        public CheckoutStarted {
            requireNonBlank(cartId, "cartId");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }

    record PurchaseCompleted(String cartId, Instant occurredAt) implements CartEvent {
        public PurchaseCompleted {
            requireNonBlank(cartId, "cartId");
            Objects.requireNonNull(occurredAt, "occurredAt");
        }
    }
}
