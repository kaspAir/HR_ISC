package org.teampulse.audit;

import org.junit.jupiter.api.Test;
import org.teampulse.common.CanonicalJson;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class AuditHashTest {

    @Test
    void kanonischesJsonIstReihenfolgeunabhaengig() {
        Map<String, Object> a = new LinkedHashMap<>();
        a.put("b", 1);
        a.put("a", List.of("x", true));
        Map<String, Object> b = new TreeMap<>(a);
        assertThat(CanonicalJson.write(a)).isEqualTo(CanonicalJson.write(b)).isEqualTo("{\"a\":[\"x\",true],\"b\":1}");
        assertThat(CanonicalJson.write(Map.of("s", "Zeile\n\"Zitat\"\\"))).isEqualTo("{\"s\":\"Zeile\\n\\\"Zitat\\\"\\\\\"}");
        assertThat(CanonicalJson.write(Map.of("n", "\u0001"))).isEqualTo("{\"n\":\"\\u0001\"}");
    }

    @Test
    void hashIstDeterministischUndKettenabhaengig() {
        UUID t = UUID.randomUUID();
        Instant at = Instant.parse("2026-12-11T10:00:00Z");
        Actor actor = new Actor(UUID.randomUUID(), "admin");
        String h1 = AuditService.hash(AuditService.GENESIS, t, at, actor, "A", "o", "1", "{}");
        String h2 = AuditService.hash(AuditService.GENESIS, t, at, actor, "A", "o", "1", "{}");
        String h3 = AuditService.hash(h1, t, at, actor, "A", "o", "1", "{}");
        String h4 = AuditService.hash(AuditService.GENESIS, t, at, actor, "A", "o", "1", "{\"x\":1}");
        assertThat(h1).isEqualTo(h2).hasSize(64);
        assertThat(h3).isNotEqualTo(h1);
        assertThat(h4).isNotEqualTo(h1);
    }
}
