package org.teampulse.it;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Audit-Kette (IAM-09, AK-IAM-6), Rollentrennung der Datenbank, Mandantentrennung (AK-ARC-7). */
class AuditAndDatabaseIT extends AbstractIT {

    @Test
    void auditKetteIntaktUndKopfAbrufbar() throws Exception {
        String admin = newAdmin();
        UUID type = typeId(admin);
        createUnit(admin, null, type, "Audit-Test");
        JsonNode v = body(getAs(admin, "/api/audit/verify").andReturnStatus(200));
        assertThat(v.get("intact").asBoolean()).isTrue();
        JsonNode head = body(getAs(admin, "/api/audit/head").andReturnStatus(200));
        assertThat(head.get("hash").asString()).isEqualTo(v.get("headHash").asString());
    }

    @Test
    void auditEreignisseUnveraenderlich() throws Exception {
        String admin = newAdmin();
        createUnit(admin, null, typeId(admin), "Unveraenderlich");
        assertThatThrownBy(() -> jdbc.sql("truncate audit_event").update()).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("update audit_event set action = 'X'").update())
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("delete from audit_event").update())
                .hasMessageContaining("append-only");
    }

    @Test
    void manipulationWirdErkannt() throws Exception {
        String admin = newAdmin();
        createUnit(admin, null, typeId(admin), "Manipulationsziel");
        long seq = jdbc.sql("select max(seq) from audit_event").query(Long.class).single();
        String original = jdbc.sql("select details_json from audit_event where seq = :s").param("s", seq)
                .query(String.class).single();
        try {
            jdbc.sql("alter table audit_event disable trigger audit_event_no_update").update();
            jdbc.sql("update audit_event set details_json = '{\"manipuliert\":true}' where seq = :s").param("s", seq).update();
            JsonNode v = body(getAs(admin, "/api/audit/verify").andReturnStatus(200));
            assertThat(v.get("intact").asBoolean()).isFalse();
            assertThat(v.get("firstBrokenSeq").asLong()).isEqualTo(seq);
        } finally {
            jdbc.sql("update audit_event set details_json = :d where seq = :s").param("d", original).param("s", seq).update();
            jdbc.sql("alter table audit_event enable trigger audit_event_no_update").update();
        }
        assertThat(body(getAs(admin, "/api/audit/verify").andReturnStatus(200)).get("intact").asBoolean()).isTrue();
    }

    @Test
    void auditEnthaeltKeineTeilnahmedaten() {
        long n = jdbc.sql("select count(*) from audit_event where action ilike '%token%' or action ilike '%answer%' or action ilike '%submission%'")
                .query(Long.class).single();
        assertThat(n).isZero();
    }

    @Test
    void laufzeitrolleOhneDdlUndOhneAuditAenderung() throws Exception {
        String pw = UUID.randomUUID().toString();
        jdbc.sql("alter role tp_app password '" + pw + "'").update();
        try (Connection c = DriverManager.getConnection(POSTGRES.getJdbcUrl(), "tp_app", pw);
             Statement s = c.createStatement()) {
            s.executeQuery("select count(*) from org_unit_version").close();
            assertThatThrownBy(() -> s.execute("create table boese (i int)")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> s.execute("update audit_event set action = 'x'")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> s.execute("delete from org_unit_version")).isInstanceOf(SQLException.class);
            assertThatThrownBy(() -> s.execute("insert into tenant (id, key, name) values (gen_random_uuid(), 'x', 'x')"))
                    .isInstanceOf(SQLException.class);
        }
    }

    @Test
    void mandantentrennung() throws Exception {
        UUID t2 = UUID.randomUUID(), h2 = UUID.randomUUID(), ty2 = UUID.randomUUID(), u2 = UUID.randomUUID();
        jdbc.sql("insert into tenant (id, key, name) values (:id, :k, 'Fremder Mandant')").param("id", t2)
                .param("k", unique("t")).update();
        jdbc.sql("insert into hierarchy (id, tenant_id, key, name, is_default) values (:h, :t, 'LINIE', 'L', true)")
                .param("h", h2).param("t", t2).update();
        jdbc.sql("insert into org_unit_type (id, tenant_id, key, label_de) values (:id, :t, 'FREMD', 'Fremd')")
                .param("id", ty2).param("t", t2).update();
        jdbc.sql("insert into org_unit (id, tenant_id, hierarchy_id) values (:u, :t, :h)").param("u", u2)
                .param("t", t2).param("h", h2).update();
        jdbc.sql("""
                insert into org_unit_version (id, tenant_id, org_unit_id, hierarchy_id, valid_from, type_id, name,
                    status, change_kind) values (gen_random_uuid(), :t, :u, :h, current_date - 1, :ty, 'Fremd', 'ACTIVE', 'CREATE')
                """).param("t", t2).param("u", u2).param("h", h2).param("ty", ty2).update();

        String admin = newAdmin();
        for (JsonNode n : body(getAs(admin, "/api/org/units").andReturnStatus(200))) {
            assertThat(n.get("id").asString()).isNotEqualTo(u2.toString());
        }
        for (JsonNode n : body(getAs(admin, "/api/org/types").andReturnStatus(200))) {
            assertThat(n.get("id").asString()).isNotEqualTo(ty2.toString());
        }
        assertThat(getAs(admin, "/api/org/units/" + u2 + "/history").status()).isEqualTo(404);
        assertThat(putAs(admin, "/api/org/units/" + u2, Map.of("typeId", ty2, "name", "x")).status()).isIn(400, 404);
        assertThat(postAs(admin, "/api/org/units", Map.of("parentId", u2, "typeId", typeId(admin), "name", "x")).status())
                .isEqualTo(400);
    }
}
