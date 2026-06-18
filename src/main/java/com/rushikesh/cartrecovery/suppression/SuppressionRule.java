package com.rushikesh.cartrecovery.suppression;

import java.util.Optional;

/**
 * A single guardrail check. Returns a reason to suppress, or empty to allow. Rules are composed in
 * a chain so new guardrails (frequency caps, cooldowns, quiet hours) plug in without changing the
 * dispatcher (README §6.7, §9).
 */
@FunctionalInterface
public interface SuppressionRule {

    Optional<SuppressionReason> evaluate(SuppressionContext context);
}
