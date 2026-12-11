package org.teampulse.audit;

import java.util.UUID;

/** Handelnde Person oder Systemprozess für das Audit-Protokoll. */
public record Actor(UUID userId, String label) {
    public static Actor system(String process) {
        return new Actor(null, "system:" + process);
    }
}
