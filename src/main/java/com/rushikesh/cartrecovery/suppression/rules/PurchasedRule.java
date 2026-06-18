package com.rushikesh.cartrecovery.suppression.rules;

import com.rushikesh.cartrecovery.suppression.SuppressionContext;
import com.rushikesh.cartrecovery.suppression.SuppressionReason;
import com.rushikesh.cartrecovery.suppression.SuppressionRule;
import java.util.Optional;

/** Suppress if the cart has already been purchased. */
public final class PurchasedRule implements SuppressionRule {

    @Override
    public Optional<SuppressionReason> evaluate(SuppressionContext context) {
        return context.cartState().purchased()
                ? Optional.of(SuppressionReason.PURCHASED)
                : Optional.empty();
    }
}
