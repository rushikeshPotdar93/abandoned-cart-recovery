package com.rushikesh.cartrecovery.time;

import java.time.Instant;

/**
 * Source of "now" for the system. Abstracted so that production code can run on a real
 * wall-clock while tests drive time deterministically with {@link FakeClock}.
 */
public interface Clock {

    Instant now();
}
