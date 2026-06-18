package com.rushikesh.cartrecovery.suppression;

import com.rushikesh.cartrecovery.suppression.rules.EmptyCartRule;
import com.rushikesh.cartrecovery.suppression.rules.OptOutRule;
import com.rushikesh.cartrecovery.suppression.rules.PurchasedRule;
import com.rushikesh.cartrecovery.suppression.rules.ResumedActivityRule;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Evaluates an ordered chain of {@link SuppressionRule}s and returns the first reason to suppress,
 * if any. Decisions are made at trigger time (README §6.7), and the chain is open for extension
 * (frequency caps, cooldowns, quiet hours) without changing the dispatcher.
 */
public final class SuppressionEngine {

    private final List<SuppressionRule> rules;

    public SuppressionEngine(List<SuppressionRule> rules) {
        this.rules = List.copyOf(Objects.requireNonNull(rules, "rules"));
    }

    /** The standard guardrail chain: purchase, empty cart, resumed activity, opt-out. */
    public static SuppressionEngine standard(OptOutRegistry optOutRegistry) {
        return new SuppressionEngine(List.of(
                new PurchasedRule(),
                new EmptyCartRule(),
                new ResumedActivityRule(),
                new OptOutRule(optOutRegistry)));
    }

    public Optional<SuppressionReason> firstSuppression(SuppressionContext context) {
        Objects.requireNonNull(context, "context");
        for (SuppressionRule rule : rules) {
            Optional<SuppressionReason> reason = rule.evaluate(context);
            if (reason.isPresent()) {
                return reason;
            }
        }
        return Optional.empty();
    }
}
