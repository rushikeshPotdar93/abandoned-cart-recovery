package com.rushikesh.cartrecovery.dispatch;

import com.rushikesh.cartrecovery.cart.CartState;
import com.rushikesh.cartrecovery.cart.CartStateProvider;
import com.rushikesh.cartrecovery.channel.ChannelType;
import com.rushikesh.cartrecovery.channel.NotificationChannel;
import com.rushikesh.cartrecovery.channel.SendIntent;
import com.rushikesh.cartrecovery.experiment.Variant;
import com.rushikesh.cartrecovery.experiment.VariantResolver;
import com.rushikesh.cartrecovery.personalization.Personalizer;
import com.rushikesh.cartrecovery.personalization.RenderedMessage;
import com.rushikesh.cartrecovery.scheduling.JobStore;
import com.rushikesh.cartrecovery.scheduling.NotificationJob;
import com.rushikesh.cartrecovery.suppression.SuppressionContext;
import com.rushikesh.cartrecovery.suppression.SuppressionEngine;
import com.rushikesh.cartrecovery.suppression.SuppressionReason;
import com.rushikesh.cartrecovery.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Picks up due jobs and decides, at trigger time, whether each should fire. For an allowed job it
 * resolves the experiment variant, renders content, and publishes via the channel strategy — and
 * marks the job FIRED <em>only after</em> a successful publish (README §6.4, §13). Suppressed jobs
 * are marked CANCELED with a reason; publish failures leave the job SCHEDULED so the next tick
 * retries it.
 *
 * <p>This is the "JobRunner / verifier" from the design skeleton.
 */
public final class Dispatcher {

    private final Clock clock;
    private final JobStore store;
    private final CartStateProvider cartStateProvider;
    private final SuppressionEngine suppression;
    private final VariantResolver variantResolver;
    private final Personalizer personalizer;
    private final Map<ChannelType, NotificationChannel> channels;

    public Dispatcher(
            Clock clock,
            JobStore store,
            CartStateProvider cartStateProvider,
            SuppressionEngine suppression,
            VariantResolver variantResolver,
            Personalizer personalizer,
            List<NotificationChannel> channels) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.store = Objects.requireNonNull(store, "store");
        this.cartStateProvider = Objects.requireNonNull(cartStateProvider, "cartStateProvider");
        this.suppression = Objects.requireNonNull(suppression, "suppression");
        this.variantResolver = Objects.requireNonNull(variantResolver, "variantResolver");
        this.personalizer = Objects.requireNonNull(personalizer, "personalizer");
        this.channels = indexByType(channels);
    }

    private static Map<ChannelType, NotificationChannel> indexByType(
            List<NotificationChannel> channels) {
        Objects.requireNonNull(channels, "channels");
        Map<ChannelType, NotificationChannel> byType = new EnumMap<>(ChannelType.class);
        for (NotificationChannel channel : channels) {
            byType.put(channel.type(), channel);
        }
        return byType;
    }

    /** Process every job due as of now and return what happened. */
    public DispatchReport dispatchDue() {
        List<NotificationJob> fired = new ArrayList<>();
        List<NotificationJob> canceled = new ArrayList<>();
        List<NotificationJob> failed = new ArrayList<>();

        for (NotificationJob job : store.findDue(clock.now())) {
            Optional<CartState> state = cartStateProvider.stateOf(job.cartId());
            if (state.isEmpty()) {
                canceled.add(cancel(job, SuppressionReason.STATE_UNAVAILABLE));
                continue;
            }

            Optional<SuppressionReason> reason =
                    suppression.firstSuppression(new SuppressionContext(job, state.get()));
            if (reason.isPresent()) {
                canceled.add(cancel(job, reason.get()));
                continue;
            }

            if (tryPublish(job)) {
                store.markFired(job.key());
                fired.add(store.find(job.key()).orElseThrow());
            } else {
                failed.add(job);
            }
        }
        return new DispatchReport(fired, canceled, failed);
    }

    private NotificationJob cancel(NotificationJob job, SuppressionReason reason) {
        store.markCanceled(job.key(), reason.name());
        return store.find(job.key()).orElseThrow();
    }

    private boolean tryPublish(NotificationJob job) {
        Variant variant = variantResolver.resolve(job);
        NotificationChannel channel = channels.get(variant.channel());
        if (channel == null) {
            throw new IllegalStateException("No channel registered for " + variant.channel());
        }
        RenderedMessage message = personalizer.render(variant, job.payload());
        SendIntent intent = new SendIntent(job.key(), job.cartId(), variant.channel(), message);
        return channel.publish(intent);
    }
}
