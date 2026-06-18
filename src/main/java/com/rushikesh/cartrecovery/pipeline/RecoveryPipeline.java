package com.rushikesh.cartrecovery.pipeline;

import com.rushikesh.cartrecovery.cart.CartEvent;
import com.rushikesh.cartrecovery.cart.InMemoryCartRepository;
import com.rushikesh.cartrecovery.channel.NotificationChannel;
import com.rushikesh.cartrecovery.detection.AbandonmentDetector;
import com.rushikesh.cartrecovery.detection.AbandonmentPolicy;
import com.rushikesh.cartrecovery.detection.CartAbandoned;
import com.rushikesh.cartrecovery.dispatch.DispatchReport;
import com.rushikesh.cartrecovery.dispatch.Dispatcher;
import com.rushikesh.cartrecovery.experiment.DefaultVariantResolver;
import com.rushikesh.cartrecovery.experiment.VariantResolver;
import com.rushikesh.cartrecovery.personalization.Personalizer;
import com.rushikesh.cartrecovery.personalization.SimplePersonalizer;
import com.rushikesh.cartrecovery.scheduling.InMemoryJobStore;
import com.rushikesh.cartrecovery.scheduling.JobStore;
import com.rushikesh.cartrecovery.scheduling.JourneyConfig;
import com.rushikesh.cartrecovery.scheduling.NotificationScheduler;
import com.rushikesh.cartrecovery.suppression.OptOutRegistry;
import com.rushikesh.cartrecovery.suppression.SuppressionEngine;
import com.rushikesh.cartrecovery.time.Clock;
import java.util.List;
import java.util.Objects;

/**
 * Wires detection → scheduling → dispatch into one component for end-to-end exercise of the
 * recovery flow. This is the fake-clock verifier's entry point: feed cart events, advance the
 * clock, then {@link #detectAndSchedule()} and {@link #dispatch()} to see which notifications fire
 * or are suppressed.
 *
 * <p>The cart repository (Cart Service stand-in) and the detector each independently consume the
 * event stream, mirroring the real architecture where the dispatcher does a strong read against the
 * Cart Service rather than against detector-local state.
 */
public final class RecoveryPipeline {

    private final Clock clock;
    private final InMemoryCartRepository cartRepository;
    private final AbandonmentDetector detector;
    private final NotificationScheduler scheduler;
    private final Dispatcher dispatcher;
    private final JobStore jobStore;

    public RecoveryPipeline(
            Clock clock,
            AbandonmentPolicy policy,
            JourneyConfig journey,
            List<NotificationChannel> channels,
            OptOutRegistry optOutRegistry,
            VariantResolver variantResolver,
            Personalizer personalizer) {
        this.clock = Objects.requireNonNull(clock, "clock");
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(journey, "journey");
        Objects.requireNonNull(optOutRegistry, "optOutRegistry");

        this.cartRepository = new InMemoryCartRepository();
        this.detector = new AbandonmentDetector(policy, clock);
        this.jobStore = new InMemoryJobStore();
        this.scheduler = new NotificationScheduler(journey, jobStore);
        this.dispatcher = new Dispatcher(
                clock,
                jobStore,
                cartRepository,
                SuppressionEngine.standard(optOutRegistry),
                variantResolver,
                personalizer,
                channels);
    }

    /** Convenience wiring with default policy/journey/variant/personalizer. */
    public static RecoveryPipeline withDefaults(
            Clock clock, List<NotificationChannel> channels, OptOutRegistry optOutRegistry) {
        return new RecoveryPipeline(
                clock,
                AbandonmentPolicy.defaults(),
                JourneyConfig.defaults(),
                channels,
                optOutRegistry,
                new DefaultVariantResolver(),
                new SimplePersonalizer());
    }

    /** Ingest a cart event into both the Cart Service store and the detector. */
    public void feed(CartEvent event) {
        cartRepository.apply(event);
        detector.onEvent(event);
    }

    /** Detect any newly abandoned carts at the current time and schedule their journeys. */
    public List<CartAbandoned> detectAndSchedule() {
        List<CartAbandoned> abandoned = detector.detect();
        abandoned.forEach(scheduler::schedule);
        return abandoned;
    }

    /** Process all jobs due at the current time. */
    public DispatchReport dispatch() {
        return dispatcher.dispatchDue();
    }

    /** Proactively cancel the remaining steps of a cart's journey. */
    public int cancelJourney(String cartId) {
        return scheduler.cancelJourney(cartId, clock.now());
    }

    public JobStore jobStore() {
        return jobStore;
    }
}
