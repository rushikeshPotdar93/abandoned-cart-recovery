package com.rushikesh.cartrecovery.scheduling;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;

class JourneyConfigTest {

    @Test
    void defaultJourneyHasThreeStepsAtThirtyMinOneHourTwentyFourHours() {
        JourneyConfig journey = JourneyConfig.defaults();

        assertEquals(3, journey.steps().size());
        assertEquals(Duration.ofMinutes(30), journey.steps().get(0).offset());
        assertEquals(Duration.ofHours(1), journey.steps().get(1).offset());
        assertEquals(Duration.ofHours(24), journey.steps().get(2).offset());
    }

    @Test
    void stepNumbersAreSequentialFromOne() {
        JourneyConfig journey = JourneyConfig.defaults();

        assertEquals(1, journey.steps().get(0).number());
        assertEquals(2, journey.steps().get(1).number());
        assertEquals(3, journey.steps().get(2).number());
    }

    @Test
    void supportsCustomOffsets() {
        JourneyConfig journey = JourneyConfig.ofOffsets("promo",
                List.of(Duration.ofMinutes(15), Duration.ofHours(2)));

        assertEquals("promo", journey.journeyId());
        assertEquals(2, journey.steps().size());
        assertEquals(Duration.ofMinutes(15), journey.steps().get(0).offset());
    }

    @Test
    void rejectsEmptyJourney() {
        assertThrows(IllegalArgumentException.class,
                () -> JourneyConfig.ofOffsets("empty", List.of()));
    }

    @Test
    void rejectsBlankJourneyId() {
        assertThrows(IllegalArgumentException.class,
                () -> JourneyConfig.ofOffsets(" ", List.of(Duration.ofMinutes(1))));
    }
}
