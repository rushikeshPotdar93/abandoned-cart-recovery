package com.rushikesh.cartrecovery.dispatch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.rushikesh.cartrecovery.cart.CartState;
import com.rushikesh.cartrecovery.cart.CartStateProvider;
import com.rushikesh.cartrecovery.cart.CartSummary;
import com.rushikesh.cartrecovery.channel.ChannelType;
import com.rushikesh.cartrecovery.channel.EmailChannel;
import com.rushikesh.cartrecovery.channel.NotificationChannel;
import com.rushikesh.cartrecovery.channel.SendIntent;
import com.rushikesh.cartrecovery.experiment.DefaultVariantResolver;
import com.rushikesh.cartrecovery.personalization.SimplePersonalizer;
import com.rushikesh.cartrecovery.scheduling.IdempotencyKey;
import com.rushikesh.cartrecovery.scheduling.InMemoryJobStore;
import com.rushikesh.cartrecovery.scheduling.JobStatus;
import com.rushikesh.cartrecovery.scheduling.JobStore;
import com.rushikesh.cartrecovery.scheduling.NotificationJob;
import com.rushikesh.cartrecovery.suppression.InMemoryOptOutRegistry;
import com.rushikesh.cartrecovery.suppression.SuppressionEngine;
import com.rushikesh.cartrecovery.time.FakeClock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DispatcherTest {

    private static final String CART_ID = "cart-1";
    private static final Instant ABANDONED_AT = Instant.parse("2026-01-01T00:00:00Z");
    private static final Instant FIRE_AT = ABANDONED_AT.plus(Duration.ofMinutes(30));
    private static final CartSummary SUMMARY = new CartSummary(CART_ID, 2, 1, 2598, List.of());

    private FakeClock clock;
    private JobStore store;
    private InMemoryOptOutRegistry optOut;
    private EmailChannel email;
    private Map<String, CartState> cartStates;

    @BeforeEach
    void setUp() {
        clock = new FakeClock(ABANDONED_AT);
        store = new InMemoryJobStore();
        optOut = new InMemoryOptOutRegistry();
        email = new EmailChannel();
        cartStates = new HashMap<>();
        cartStates.put(CART_ID, new CartState(CART_ID, false, false, ABANDONED_AT));
    }

    private Dispatcher dispatcher(NotificationChannel channel) {
        CartStateProvider provider = id -> Optional.ofNullable(cartStates.get(id));
        return new Dispatcher(
                clock,
                store,
                provider,
                SuppressionEngine.standard(optOut),
                new DefaultVariantResolver(),
                new SimplePersonalizer(),
                List.of(channel));
    }

    private NotificationJob scheduleStep1() {
        NotificationJob job = NotificationJob.scheduled(
                new IdempotencyKey(CART_ID, "journey-1", 1), FIRE_AT, ABANDONED_AT, SUMMARY);
        store.save(job);
        return job;
    }

    @Test
    void doesNothingWhenNoJobsAreDue() {
        scheduleStep1();
        clock.advanceTo(FIRE_AT.minusSeconds(1));

        DispatchReport report = dispatcher(email).dispatchDue();

        assertEquals(0, report.totalProcessed());
    }

    @Test
    void firesDueJobAndMarksItFiredOnlyAfterSuccessfulPublish() {
        scheduleStep1();
        clock.advanceTo(FIRE_AT);

        DispatchReport report = dispatcher(email).dispatchDue();

        assertEquals(1, report.fired().size());
        assertEquals(1, email.published().size());
        SendIntent sent = email.published().get(0);
        assertEquals(ChannelType.EMAIL, sent.channel());
        assertEquals(JobStatus.FIRED,
                store.find(new IdempotencyKey(CART_ID, "journey-1", 1)).orElseThrow().status());
    }

    @Test
    void publishFailureLeavesJobScheduledForRetryAndDoesNotMarkFired() {
        scheduleStep1();
        clock.advanceTo(FIRE_AT);
        NotificationChannel failing = new FailingEmailChannel();

        DispatchReport report = dispatcher(failing).dispatchDue();

        assertEquals(1, report.failed().size());
        assertTrue(report.fired().isEmpty());
        assertEquals(JobStatus.SCHEDULED,
                store.find(new IdempotencyKey(CART_ID, "journey-1", 1)).orElseThrow().status());
    }

    @Test
    void retryAfterTransientFailureEventuallyFires() {
        scheduleStep1();
        clock.advanceTo(FIRE_AT);
        ToggleEmailChannel flaky = new ToggleEmailChannel();
        Dispatcher dispatcher = dispatcher(flaky);

        assertEquals(1, dispatcher.dispatchDue().failed().size());
        assertEquals(1, dispatcher.dispatchDue().fired().size());
        assertEquals(JobStatus.FIRED,
                store.find(new IdempotencyKey(CART_ID, "journey-1", 1)).orElseThrow().status());
    }

    @Test
    void suppressesAndCancelsWhenCartPurchased() {
        scheduleStep1();
        cartStates.put(CART_ID, new CartState(CART_ID, true, false, ABANDONED_AT));
        clock.advanceTo(FIRE_AT);

        DispatchReport report = dispatcher(email).dispatchDue();

        assertEquals(1, report.canceled().size());
        assertEquals("PURCHASED", report.canceled().get(0).cancelReason());
        assertTrue(email.published().isEmpty());
    }

    @Test
    void suppressesWhenStateUnavailable() {
        scheduleStep1();
        cartStates.clear();
        clock.advanceTo(FIRE_AT);

        DispatchReport report = dispatcher(email).dispatchDue();

        assertEquals(1, report.canceled().size());
        assertEquals("STATE_UNAVAILABLE", report.canceled().get(0).cancelReason());
    }

    @Test
    void firedJobIsNotDispatchedAgainOnTheNextTick() {
        scheduleStep1();
        clock.advanceTo(FIRE_AT);
        Dispatcher dispatcher = dispatcher(email);

        dispatcher.dispatchDue();
        DispatchReport second = dispatcher.dispatchDue();

        assertEquals(0, second.totalProcessed());
        assertEquals(1, email.published().size(), "no duplicate publish");
    }

    @Test
    void routesToTheChannelChosenByTheResolvedVariant() {
        scheduleStep1();
        clock.advanceTo(FIRE_AT);
        com.rushikesh.cartrecovery.channel.SmsChannel sms =
                new com.rushikesh.cartrecovery.channel.SmsChannel();
        CartStateProvider provider = id -> Optional.ofNullable(cartStates.get(id));
        Dispatcher dispatcher = new Dispatcher(
                clock,
                store,
                provider,
                SuppressionEngine.standard(optOut),
                job -> new com.rushikesh.cartrecovery.experiment.Variant(
                        "treatment", ChannelType.SMS, "v2"),
                new SimplePersonalizer(),
                List.of(email, sms));

        dispatcher.dispatchDue();

        assertEquals(1, sms.published().size());
        assertTrue(email.published().isEmpty());
    }

    private static final class FailingEmailChannel implements NotificationChannel {
        @Override
        public ChannelType type() {
            return ChannelType.EMAIL;
        }

        @Override
        public boolean publish(SendIntent intent) {
            return false;
        }
    }

    private static final class ToggleEmailChannel implements NotificationChannel {
        private boolean shouldSucceed = false;

        @Override
        public ChannelType type() {
            return ChannelType.EMAIL;
        }

        @Override
        public boolean publish(SendIntent intent) {
            boolean result = shouldSucceed;
            shouldSucceed = true;
            return result;
        }
    }
}
