package com.rushikesh.cartrecovery.personalization;

import com.rushikesh.cartrecovery.cart.CartSummary;
import com.rushikesh.cartrecovery.experiment.Variant;

/** Renders message content from a cart summary for a given (versioned) variant. */
@FunctionalInterface
public interface Personalizer {

    RenderedMessage render(Variant variant, CartSummary summary);
}
