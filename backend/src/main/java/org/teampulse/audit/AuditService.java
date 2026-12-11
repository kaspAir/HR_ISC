package org.teampulse.audit;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.common.CanonicalJson;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hash-verkettetes, append-only Audit-Protokoll (IAM-09).
 * Protokolliert ausschliesslich administrative Handlungen – nie Teilnahme- oder Antwortdaten.
 */
@Service
public class AuditService {

    public static final String GENESIS = "0".repeat(64);

    private final JdbcClient jdbc;
    private final Clock clock;

    public AuditService(JdbcClient jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    /** Muss innerhalb der fachlichen Transaktion aufgerufen werden (gemeinsamer Commit). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID tenantId, Actor actor, String action, String objectType, Object objectId,
                       Map<String, ?> details) {
        // Serialisiert die Kettenbildung je Mandant.
        jdbc.sql("select pg_advisory_xact_lock(hashtext(:k))").param("k", "audit:" + tenantId)
                .query().singleRow();
        String prev = jdbc.sql("select hash from audit_event where tenant_id = :t order by seq desc limit 1")
                .param("t", tenantId).query(String.class).optional().orElse(GENESIS);
        Instant at = Instant.now(clock).truncatedTo(ChronoUnit.MICROS);
        String detailsJson = CanonicalJson.write(details == null ? Map.of() : details);
        String oid = objectId == null ? null : objectId.toString();
        String hash = hash(prev, tenantId, at, actor, action, objectType, oid, detailsJson);
        jdbc.sql("""
                insert into audit_event (tenant_id, at, actor_user_id, actor_label, action, object_type,
                                         object_id, details_json, prev_hash, hash)
                values (:t, :at, :actor, :label, :action, :otype, :oid, :details, :prev, :hash)
                """)
                .param("t", tenantId).param("at", Timestamp.from(at)).param("actor", actor.userId())
                .param("label", actor.label()).param("action", action).param("otype", objectType)
                .param("oid", oid).param("details", detailsJson).param("prev", prev).param("hash", hash)
                .update();
    }

    static String hash(String prev, UUID tenantId, Instant at, Actor actor, String action, String objectType,
                       String objectId, String detailsJson) {
        return hash(prev, tenantId, at, actor.userId(), actor.label(), action, objectType, objectId, detailsJson);
    }

    static String hash(String prev, UUID tenantId, Instant at, UUID actorId, String actorLabel, String action,
                       String objectType, String objectId, String detailsJson) {
        String material = String.join("\u001f", prev, tenantId.toString(), at.toString(),
                String.valueOf(actorId), actorLabel, action, objectType, String.valueOf(objectId), detailsJson);
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(material.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    public List<AuditEvent> list(UUID tenantId, Long beforeSeq, int limit) {
        return jdbc.sql("""
                select seq, at, actor_user_id, actor_label, action, object_type, object_id, details_json, prev_hash, hash
                from audit_event where tenant_id = :t and (:before::bigint is null or seq < :before::bigint)
                order by seq desc limit :limit
                """)
                .param("t", tenantId).param("before", beforeSeq).param("limit", Math.min(Math.max(limit, 1), 500))
                .query((rs, i) -> new AuditEvent(rs.getLong("seq"), rs.getTimestamp("at").toInstant(),
                        rs.getObject("actor_user_id", UUID.class), rs.getString("actor_label"), rs.getString("action"),
                        rs.getString("object_type"), rs.getString("object_id"), rs.getString("details_json"),
                        rs.getString("prev_hash"), rs.getString("hash")))
                .list();
    }

    public record VerificationResult(boolean intact, long checkedEvents, Long firstBrokenSeq, String headHash) {
    }

    /** Prüft die gesamte Kette eines Mandanten. */
    @Transactional(readOnly = true)
    public VerificationResult verify(UUID tenantId) {
        final String[] prev = {GENESIS};
        final long[] count = {0};
        final Long[] broken = {null};
        jdbc.sql("""
                select seq, at, actor_user_id, actor_label, action, object_type, object_id, details_json, prev_hash, hash
                from audit_event where tenant_id = :t order by seq asc
                """).param("t", tenantId).query(rs -> {
            if (broken[0] != null) {
                return;
            }
            long seq = rs.getLong("seq");
            String expected = hash(prev[0], tenantId, rs.getTimestamp("at").toInstant(),
                    rs.getObject("actor_user_id", UUID.class), rs.getString("actor_label"), rs.getString("action"),
                    rs.getString("object_type"), rs.getString("object_id"), rs.getString("details_json"));
            if (!prev[0].equals(rs.getString("prev_hash")) || !expected.equals(rs.getString("hash"))) {
                broken[0] = seq;
                return;
            }
            prev[0] = expected;
            count[0]++;
        });
        return new VerificationResult(broken[0] == null, count[0], broken[0], prev[0]);
    }

    public record Head(long seq, String hash, Instant at) {
    }

    /** Kettenkopf für die externe Verankerung (E-08, Ablage noch offen). */
    public Head head(UUID tenantId) {
        return jdbc.sql("select seq, hash, at from audit_event where tenant_id = :t order by seq desc limit 1")
                .param("t", tenantId)
                .query((rs, i) -> new Head(rs.getLong("seq"), rs.getString("hash"), rs.getTimestamp("at").toInstant()))
                .optional().orElse(new Head(0, GENESIS, null));
    }
}
