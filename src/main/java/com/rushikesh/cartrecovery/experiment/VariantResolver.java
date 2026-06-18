package com.rushikesh.cartrecovery.experiment;

import com.rushikesh.cartrecovery.scheduling.NotificationJob;

/**
 * Resolves the experiment {@link Variant} for a job at trigger time. This is the seam where a full
 * experimentation service (deterministic assignment, holdouts, exposure logging) would plug in;
 * here a fixed default is enough for the exercise.
 */
@FunctionalInterface
public interface VariantResolver {

    Variant resolve(NotificationJob job);
}
