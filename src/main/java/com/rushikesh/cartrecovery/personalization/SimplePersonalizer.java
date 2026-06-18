package com.rushikesh.cartrecovery.personalization;

import com.rushikesh.cartrecovery.cart.CartSummary;
import com.rushikesh.cartrecovery.experiment.Variant;

/**
 * Data-driven (if minimal) personalizer: builds a recovery message from the cart summary. The
 * template version from the variant is recorded so different experiment treatments render
 * differently; richer/versioned templates would slot in behind the same interface.
 */
public final class SimplePersonalizer implements Personalizer {

    @Override
    public RenderedMessage render(Variant variant, CartSummary summary) {
        String title = "You left %d item(s) in your cart".formatted(summary.totalQuantity());
        String body = "Come back and check out — your cart total is %s (template %s)."
                .formatted(formatAmount(summary.totalAmountCents()), variant.templateVersion());
        return new RenderedMessage(title, body);
    }

    private static String formatAmount(long cents) {
        return "$%d.%02d".formatted(cents / 100, Math.abs(cents % 100));
    }
}
