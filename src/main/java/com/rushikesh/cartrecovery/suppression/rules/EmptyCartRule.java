package com.rushikesh.cartrecovery.suppression.rules;

import com.rushikesh.cartrecovery.suppression.SuppressionContext;
import com.rushikesh.cartrecovery.suppression.SuppressionReason;
import com.rushikesh.cartrecovery.suppression.SuppressionRule;
import java.util.Optional;

/** Suppress if the cart no longer has any items (e.g. everything was removed). */
public final class EmptyCartRule implements SuppressionRule {

    @Override
    public Optional<SuppressionReason> evaluate(SuppressionContext context) {
        return context.cartState().empty()
                ? Optional.of(SuppressionReason.CART_EMPTY)
                : Optional.empty();
    }
}
