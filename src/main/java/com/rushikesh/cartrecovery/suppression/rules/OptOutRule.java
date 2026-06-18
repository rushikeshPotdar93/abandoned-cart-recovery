package com.rushikesh.cartrecovery.suppression.rules;

import com.rushikesh.cartrecovery.suppression.OptOutRegistry;
import com.rushikesh.cartrecovery.suppression.SuppressionContext;
import com.rushikesh.cartrecovery.suppression.SuppressionReason;
import com.rushikesh.cartrecovery.suppression.SuppressionRule;
import java.util.Objects;
import java.util.Optional;

/** Suppress if the recipient has opted out of recovery notifications. */
public final class OptOutRule implements SuppressionRule {

    private final OptOutRegistry registry;

    public OptOutRule(OptOutRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    @Override
    public Optional<SuppressionReason> evaluate(SuppressionContext context) {
        return registry.isOptedOut(context.job().cartId())
                ? Optional.of(SuppressionReason.OPTED_OUT)
                : Optional.empty();
    }
}
