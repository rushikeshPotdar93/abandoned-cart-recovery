package com.rushikesh.cartrecovery.detection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class AbandonmentPolicyTest {

    @Test
    void defaultsToThirtyMinuteInactivityWindow() {
        assertEquals(Duration.ofMinutes(30), AbandonmentPolicy.defaults().inactivityThreshold());
    }

    @Test
    void factoryBuildsFromMinutes() {
        assertEquals(Duration.ofMinutes(45),
                AbandonmentPolicy.ofInactivityMinutes(45).inactivityThreshold());
    }

    @Test
    void rejectsZeroThreshold() {
        assertThrows(IllegalArgumentException.class,
                () -> new AbandonmentPolicy(Duration.ZERO));
    }

    @Test
    void rejectsNegativeThreshold() {
        assertThrows(IllegalArgumentException.class,
                () -> new AbandonmentPolicy(Duration.ofMinutes(-1)));
    }
}
