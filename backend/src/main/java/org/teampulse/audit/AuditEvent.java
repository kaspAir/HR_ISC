package org.teampulse.audit;

import java.time.Instant;
import java.util.UUID;

public record AuditEvent(long seq, Instant at, UUID actorUserId, String actorLabel, String action,
                         String objectType, String objectId, String detailsJson, String prevHash, String hash) {
}
