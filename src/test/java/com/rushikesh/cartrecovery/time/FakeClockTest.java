package com.rushikesh.cartrecovery.time;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class FakeClockTest {

    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    @Test
    void startsAtTheProvidedInstant() {
        FakeClock clock = new FakeClock(START);
        assertEquals(START, clock.now());
    }

    @Test
    void advanceMovesTimeForwardByDuration() {
        FakeClock clock = new FakeClock(START);

        clock.advance(Duration.ofMinutes(30));

        assertEquals(START.plus(Duration.ofMinutes(30)), clock.now());
    }

    @Test
    void advanceIsCumulative() {
        FakeClock clock = new FakeClock(START);

        clock.advance(Duration.ofMinutes(30));
        clock.advance(Duration.ofHours(1));

        assertEquals(START.plus(Duration.ofMinutes(90)), clock.now());
    }

    @Test
    void cannotAdvanceByNegativeDuration() {
        FakeClock clock = new FakeClock(START);

        assertThrows(IllegalArgumentException.class, () -> clock.advance(Duration.ofMinutes(-1)));
    }

    @Test
    void advanceToMovesToAnAbsoluteInstant() {
        FakeClock clock = new FakeClock(START);
        Instant target = START.plus(Duration.ofDays(1));

        clock.advanceTo(target);

        assertEquals(target, clock.now());
    }

    @Test
    void advanceToCannotMoveBackwardsInTime() {
        FakeClock clock = new FakeClock(START);

        assertThrows(IllegalArgumentException.class,
                () -> clock.advanceTo(START.minusSeconds(1)));
    }

    @Test
    void implementsClockSoItCanBeInjectedAnywhere() {
        Clock clock = new FakeClock(START);
        assertTrue(clock.now().equals(START));
    }
}
