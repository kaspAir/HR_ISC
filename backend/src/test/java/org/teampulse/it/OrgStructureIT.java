package org.teampulse.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Organisationsmanagement: ORG-01…06, AK-ORG-1…5, AK-ORG-8. */
class OrgStructureIT extends AbstractIT {

    String admin;
    UUID type;

    @BeforeEach
    void setUp() throws Exception {
        admin = newAdmin();
        type = typeId(admin);
    }

    private Map<String, Object> m(Object... kv) {
        Map<String, Object> r = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) r.put((String) kv[i], kv[i + 1]);
        return r;
    }

    private JsonNode unitsAt(LocalDate d) throws Exception {
        return body(getAs(admin, "/api/org/units?date=" + d).andReturnStatus(200));
    }

    private JsonNode find(JsonNode list, UUID id) {
        for (JsonNode n : list) if (n.get("id").asString().equals(id.toString())) return n;
        return null;
    }

    @Test
    void beliebigTiefeHierarchie_15Ebenen() throws Exception {
        UUID parent = null;
        List<UUID> chain = new ArrayList<>();
        for (int i = 0; i < 15; i++) {
            parent = createUnit(admin, parent, type, "Ebene " + i);
            chain.add(parent);
        }
        JsonNode units = unitsAt(today());
        for (int i = 1; i < chain.size(); i++) {
            assertThat(find(units, chain.get(i)).get("parentId").asString()).isEqualTo(chain.get(i - 1).toString());
        }
    }

    @Test
    void zyklusWirdVerhindert() throws Exception {
        UUID a = createUnit(admin, null, type, "A");
        UUID b = createUnit(admin, a, type, "B");
        UUID c = createUnit(admin, b, type, "C");
        var r = postAs(admin, "/api/org/units/" + a + "/move", m("newParentId", c));
        assertThat(r.status()).isEqualTo(409);
        assertThat(body(r.content()).get("code").asString()).isEqualTo("CYCLE");
        var self = postAs(admin, "/api/org/units/" + a + "/move", m("newParentId", a));
        assertThat(self.status()).isEqualTo(409);
        // Struktur unverändert
        assertThat(find(unitsAt(today()), a).get("parentId").isNull()).isTrue();
    }

    @Test
    void zyklusAuchMitKuenftigerAenderungVerhindert() throws Exception {
        UUID a = createUnit(admin, null, type, "A");
        UUID b = createUnit(admin, null, type, "B");
        // Künftig: B unter A
        postAs(admin, "/api/org/units/" + b + "/move", m("newParentId", a, "effectiveDate", today().plusDays(30)))
                .andReturnStatus(200);
        // Heute: A unter B – ab dem Stichtag in 30 Tagen entstünde ein Zyklus
        var r = postAs(admin, "/api/org/units/" + a + "/move", m("newParentId", b, "effectiveDate", today().plusDays(10)));
        assertThat(r.status()).isEqualTo(409);
        assertThat(body(r.content()).get("code").asString()).isEqualTo("CYCLE");
    }

    @Test
    void verschiebenMitStichtagUndHistorie() throws Exception {
        UUID a = createUnit(admin, null, type, "Bereich A");
        UUID b = createUnit(admin, null, type, "Bereich B");
        UUID x = createUnit(admin, a, type, "Team X");
        LocalDate d = today().plusDays(7);
        postAs(admin, "/api/org/units/" + x + "/move", m("newParentId", b, "effectiveDate", d, "reason", "Reorganisation"))
                .andReturnStatus(200);
        assertThat(find(unitsAt(d.minusDays(1)), x).get("parentId").asString()).isEqualTo(a.toString());
        assertThat(find(unitsAt(d), x).get("parentId").asString()).isEqualTo(b.toString());
        JsonNode h = body(getAs(admin, "/api/org/units/" + x + "/history").andReturnStatus(200));
        assertThat(h.size()).isEqualTo(2);
        assertThat(h.get(0).get("validTo").asString()).isEqualTo(d.toString());
        assertThat(h.get(1).get("changeKind").asString()).isEqualTo("MOVE");
    }

    @Test
    void rueckwirkendeAenderungAbgelehnt() throws Exception {
        UUID a = createUnit(admin, null, type, "A");
        var r = putAs(admin, "/api/org/units/" + a, m("typeId", type, "name", "A neu", "effectiveDate", today().minusDays(1)));
        assertThat(r.status()).isEqualTo(409);
        assertThat(body(r.content()).get("code").asString()).isEqualTo("RETROACTIVE_CHANGE");
    }

    @Test
    void gleicherStichtagErsetztTagesversion() throws Exception {
        UUID a = createUnit(admin, null, type, "A");
        putAs(admin, "/api/org/units/" + a, m("typeId", type, "name", "A korrigiert")).andReturnStatus(200);
        JsonNode h = body(getAs(admin, "/api/org/units/" + a + "/history").andReturnStatus(200));
        assertThat(h.size()).isEqualTo(1);
        assertThat(h.get(0).get("name").asString()).isEqualTo("A korrigiert");
    }

    @Test
    void archivierenNurOhneAktiveUntereinheiten() throws Exception {
        UUID a = createUnit(admin, null, type, "A");
        UUID b = createUnit(admin, a, type, "B");
        LocalDate d = today().plusDays(1);
        var r = postAs(admin, "/api/org/units/" + a + "/archive", m("effectiveDate", d));
        assertThat(r.status()).isEqualTo(409);
        assertThat(body(r.content()).get("code").asString()).isEqualTo("ACTIVE_UNDER_ARCHIVED");
        postAs(admin, "/api/org/units/" + b + "/archive", m("effectiveDate", d)).andReturnStatus(200);
        postAs(admin, "/api/org/units/" + a + "/archive", m("effectiveDate", d)).andReturnStatus(200);
        // Historie bleibt, archivierte Einheit ist nicht mehr änderbar
        assertThat(find(unitsAt(d), a).get("status").asString()).isEqualTo("ARCHIVED");
        assertThat(find(unitsAt(today()), a).get("status").asString()).isEqualTo("ACTIVE");
        var again = putAs(admin, "/api/org/units/" + a, m("typeId", type, "name", "x", "effectiveDate", d.plusDays(1)));
        assertThat(again.status()).isEqualTo(409);
        // Keine neue Einheit unter archivierter Einheit
        var child = postAs(admin, "/api/org/units", m("parentId", a, "typeId", type, "name", "neu", "effectiveDate", d));
        assertThat(child.status()).isEqualTo(409);
    }

    @Test
    void unbekannteUebergeordneteEinheitAbgelehnt() throws Exception {
        var r = postAs(admin, "/api/org/units", m("parentId", UUID.randomUUID(), "typeId", type, "name", "x"));
        assertThat(r.status()).isEqualTo(400);
    }

    @Test
    void versionenUeberlappenNie_DbConstraint() throws Exception {
        UUID a = createUnit(admin, null, type, "A");
        var v = org.openVersion(tenant.tenantId(), a).orElseThrow();
        assertThatThrownBy(() -> org.insertVersion(tenant.tenantId(), new org.teampulse.org.OrgRepository.VersionRow(
                UUID.randomUUID(), a, v.hierarchyId(), v.validFrom().plusDays(5), null, null, type, "Doppel",
                null, null, "ACTIVE", "UPDATE", null, null, null))).hasMessageContaining("exclu");
    }

    @Test
    void jedeVersionGehoertZuEinerHierarchie_E04() throws Exception {
        UUID a = createUnit(admin, null, type, "A");
        var v = org.openVersion(tenant.tenantId(), a).orElseThrow();
        assertThat(v.hierarchyId()).isEqualTo(org.defaultHierarchy(tenant.tenantId()));
    }

    @Test
    void aenderungenWerdenProtokolliert() throws Exception {
        UUID a = createUnit(admin, null, type, "Protokolliert");
        long n = jdbc.sql("select count(*) from audit_event where object_id = :id and action = 'ORG_UNIT_CREATED'")
                .param("id", a.toString()).query(Long.class).single();
        assertThat(n).isEqualTo(1);
    }

    @Test
    void ungueltigeEingabenAbgelehnt() throws Exception {
        assertThat(postAs(admin, "/api/org/units", m("typeId", type, "name", " ")).status()).isEqualTo(400);
        assertThat(postAs(admin, "/api/org/units", m("typeId", UUID.randomUUID(), "name", "x")).status()).isEqualTo(400);
        assertThat(postAs(admin, "/api/org/units", m("typeId", type, "name", "x", "sizeBand", "7")).status()).isEqualTo(400);
        assertThat(postAs(admin, "/api/org/types", m("key", "kein gültiger key", "labelDe", "x")).status()).isEqualTo(400);
    }
}
