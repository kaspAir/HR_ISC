package org.teampulse.it;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

/** Steuerbare Uhr für Tests künftiger Stichtage (N-4). Standard: Systemzeit ohne Verschiebung. */
public class TestClock extends Clock {
    private final ZoneId zone = ZoneId.of("Europe/Zurich");
    private volatile Duration offset = Duration.ZERO;

    public void advanceDays(long days) {
        offset = offset.plusDays(days);
    }

    public void reset() {
        offset = Duration.ZERO;
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }

    @Override
    public Instant instant() {
        return Instant.now().plus(offset);
    }
}
