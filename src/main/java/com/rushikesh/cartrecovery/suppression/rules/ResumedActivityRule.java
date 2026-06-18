package com.rushikesh.cartrecovery.suppression.rules;

import com.rushikesh.cartrecovery.suppression.SuppressionContext;
import com.rushikesh.cartrecovery.suppression.SuppressionReason;
import com.rushikesh.cartrecovery.suppression.SuppressionRule;
import java.util.Optional;

/**
 * Suppress if the user has been active again after the abandonment that scheduled this job. A
 * fresh abandonment cycle will handle them, so this (now stale) job should not fire.
 */
public final class ResumedActivityRule implements SuppressionRule {

    @Override
    public Optional<SuppressionReason> evaluate(SuppressionContext context) {
        var scheduledFor = context.job().abandonedAt();
        return context.cartState().lastActivity()
                .filter(lastActivity -> lastActivity.isAfter(scheduledFor))
                .map(ignored -> SuppressionReason.RESUMED_ACTIVITY);
    }
}
