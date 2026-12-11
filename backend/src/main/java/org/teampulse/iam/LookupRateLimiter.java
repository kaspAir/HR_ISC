package org.teampulse.iam;

import org.springframework.stereotype.Component;
import org.teampulse.common.TeamPulseProperties;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * N-7: Begrenzung der exakten Benutzersuche je Person (gleitendes Fenster von einer Stunde).
 * Einfache In-Memory-Umsetzung für eine Instanz; bei mehreren Instanzen ist ein gemeinsamer Zähler nötig
 * (Restrisiko, ADR-0009).
 */
@Component
public class LookupRateLimiter {

    private final Map<UUID, Deque<Instant>> calls = new ConcurrentHashMap<>();
    private final int limit;
    private final Clock clock;

    public LookupRateLimiter(TeamPulseProperties props, Clock clock) {
        this.limit = props.security().lookupLimitPerHourOrDefault();
        this.clock = clock;
    }

    /** true, wenn der Aufruf zulässig ist (und gezählt wurde). */
    public boolean tryAcquire(UUID userId) {
        Instant now = Instant.now(clock);
        Deque<Instant> q = calls.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && q.peekFirst().isBefore(now.minus(Duration.ofHours(1)))) {
                q.pollFirst();
            }
            if (q.size() >= limit) {
                return false;
            }
            q.addLast(now);
            return true;
        }
    }
}
