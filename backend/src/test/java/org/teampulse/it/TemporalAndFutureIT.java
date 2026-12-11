package org.teampulse.it;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.teampulse.iam.Permission;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * N-2 (zeitliche Grenzen der Vergabe), N-3 / E-30b (SoD unter Berücksichtigung geplanter Strukturänderungen
 * und Zuweisungen) und N-4 (Rechte bei künftig wirksamen Änderungen, steuerbare Testuhr).
 */
class TemporalAndFutureIT extends AbstractIT {

    String admin, superAssigner;
    UUID type, root, vs1, vs2, t1, t3, reader, all;

    @BeforeEach
    void setUp() throws Exception {
        admin = newAdmin();
        type = typeId(admin);
        root = createUnit(admin, null, type, "Wurzel");
        vs1 = createUnit(admin, root, type, "VS1");
        vs2 = createUnit(admin, root, type, "VS2");
        t1 = createUnit(admin, vs1, type, "T1");
        t3 = createUnit(admin, vs2, type, "T3");
        reader = customRole(Permission.ORG_READ);
        all = customRole(Permission.values());
        superAssigner = unique("super");
        grantRole(createUser(superAssigner), all, null, false, today(), null);
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private Map<String, Object> assign(UUID user, UUID roleId, UUID unit, boolean inherit, LocalDate from, LocalDate to) {
        Map<String, Object> m = new HashMap<>();
        m.put("userId", user);
        m.put("roleId", roleId);
        m.put("orgUnitId", unit);
        m.put("includeDescendants", inherit);
        if (from != null) m.put("validFrom", from.toString());
        if (to != null) m.put("validTo", to.toString());
        return m;
    }

    private String code(AbstractIT.Call c) throws Exception {
        return body(c.content()).get("code").asString();
    }

    // ---------------- N-2 ----------------

    @Test
    void vergabeNichtUeberEigeneBefristungHinaus() throws Exception {
        String g = unique("g");
        UUID gr = customRole(Permission.IAM_ASSIGN, Permission.ORG_READ);
        grantRole(createUser(g), gr, vs1, true, today(), today().plusDays(30));
        UUID target = createUser(unique("z"));
        var unbefristet = postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, null));
        assertThat(unbefristet.status()).isEqualTo(409);
        assertThat(code(unbefristet)).isEqualTo("VALIDITY_EXCEEDS_GRANTOR");
        assertThat(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, today().plusDays(31))).status())
                .isEqualTo(409);
        assertThat(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, today().plusDays(40), today().plusDays(50))).status())
                .isEqualTo(409);
        assertThat(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, today().plusDays(30))).status())
                .isEqualTo(201);
    }

    @Test
    void zeitlicheLueckenWerdenNichtUeberbrueckt() throws Exception {
        String g = unique("g");
        UUID gid = createUser(g);
        UUID gr = customRole(Permission.IAM_ASSIGN, Permission.ORG_READ);
        grantRole(gid, gr, vs1, true, today(), today().plusDays(30));
        grantRole(gid, gr, vs1, true, today().plusDays(40), null);
        UUID target = createUser(unique("z"));
        assertThat(code(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, null))))
                .isEqualTo("VALIDITY_EXCEEDS_GRANTOR");
        assertThat(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, today().plusDays(35), null)).status())
                .isEqualTo(409);
        // Vollständig innerhalb der zweiten Berechtigung
        assertThat(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, today().plusDays(40), null)).status())
                .isEqualTo(201);
    }

    @Test
    void auchWeitergegebeneRechteZeitlichBegrenzt() throws Exception {
        String g = unique("g");
        UUID gid = createUser(g);
        grantRole(gid, customRole(Permission.IAM_ASSIGN), vs1, true, today(), null);
        grantRole(gid, customRole(Permission.ORG_READ), vs1, true, today(), today().plusDays(10));
        UUID target = createUser(unique("z"));
        var c = postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, null));
        assertThat(code(c)).isEqualTo("VALIDITY_EXCEEDS_GRANTOR");
        assertThat(body(c.content()).get("message").asString()).contains("ORG_READ");
        assertThat(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, today().plusDays(10))).status())
                .isEqualTo(201);
    }

    @Test
    void geplanteStrukturaenderungBegrenztVergabebereich() throws Exception {
        String g = unique("g");
        grantRole(createUser(g), customRole(Permission.IAM_ASSIGN, Permission.ORG_READ), vs1, true, today(), null);
        postAs(admin, "/api/org/units/" + t1 + "/move", Map.of("newParentId", vs2, "effectiveDate", today().plusDays(20).toString()))
                .andReturnStatus(200);
        UUID target = createUser(unique("z"));
        assertThat(code(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, null))))
                .isEqualTo("VALIDITY_EXCEEDS_GRANTOR");
        assertThat(postAs(g, "/api/iam/assignments", assign(target, reader, t1, false, null, today().plusDays(20))).status())
                .isEqualTo(201);
    }

    // ---------------- N-3 / E-30b ----------------

    @Test
    void kuenftigeVerschiebungMitSodKonfliktWirdAbgelehnt() throws Exception {
        String uname = unique("konflikt");
        UUID u = createUser(uname);
        UUID tokenAssignment = grantRole(u, roleId("TOKEN_DISTRIBUTION"), vs1, true, today(), null);
        UUID leadAssignment = grantRole(u, roleId("TEAM_LEAD"), t3, false, today(), null);
        LocalDate d = today().plusDays(30);
        var c = postAs(admin, "/api/org/units/" + t3 + "/move", Map.of("newParentId", vs1, "effectiveDate", d.toString()));
        assertThat(c.status()).isEqualTo(409);
        JsonNode b = body(c.content());
        assertThat(b.get("code").asString()).isEqualTo("SOD_STRUCTURE");
        JsonNode conflict = b.get("details").get("conflicts").get(0);
        assertThat(conflict.get("username").asString()).isEqualTo(uname);
        assertThat(conflict.get("rule").asString()).isEqualTo("SOD-5");
        assertThat(conflict.get("firstDate").asString()).isEqualTo(d.toString());
        assertThat(conflict.get("assignmentsInYourScope").toString()).contains(tokenAssignment.toString(), leadAssignment.toString());
        // Struktur unverändert
        assertThat(org.history(tenant.tenantId(), t3)).hasSize(1);
    }

    @Test
    void ablehnungLegtNurInformationenImEigenenBereichOffen() throws Exception {
        String uname = unique("verdeckt");
        UUID u = createUser(uname);
        UUID tokenAssignment = grantRole(u, roleId("TOKEN_DISTRIBUTION"), vs1, true, today(), null);
        grantRole(u, roleId("TEAM_LEAD"), t3, false, today(), null);
        // Strukturverantwortliche ohne IAM_ASSIGN: nur Anzahl, keine Namen
        String editor = unique("editor");
        grantRole(createUser(editor), customRole(Permission.ORG_EDIT, Permission.ORG_READ), null, false, today(), null);
        var c = postAs(editor, "/api/org/units/" + t3 + "/move", Map.of("newParentId", vs1));
        assertThat(c.status()).isEqualTo(409);
        assertThat(c.content()).doesNotContain(uname).doesNotContain(u.toString());
        JsonNode d = body(c.content()).get("details");
        assertThat(d.get("conflicts").size()).isZero();
        assertThat(d.get("accountsOutsideYourScope").toString()).contains("SOD-5");
        // Mit IAM_ASSIGN nur auf VS1: Konto sichtbar, aber nur die Zuweisung im eigenen Bereich
        String partial = unique("teil");
        UUID pid = createUser(partial);
        grantRole(pid, customRole(Permission.ORG_EDIT, Permission.ORG_READ), null, false, today(), null);
        grantRole(pid, customRole(Permission.IAM_ASSIGN), vs1, true, today(), null);
        JsonNode p = body(postAs(partial, "/api/org/units/" + t3 + "/move", Map.of("newParentId", vs1)).content());
        JsonNode conflict = p.get("details").get("conflicts").get(0);
        assertThat(conflict.get("username").asString()).isEqualTo(uname);
        assertThat(conflict.get("assignmentsInYourScope").toString()).contains(tokenAssignment.toString());
        assertThat(conflict.get("assignmentsInYourScope").size()).isEqualTo(1);
    }

    @Test
    void zuweisungBeruecksichtigtGeplanteStrukturaenderung() throws Exception {
        UUID u = createUser(unique("u"));
        grantRole(u, roleId("TEAM_LEAD"), t3, false, today(), null);
        // Geplant: T3 kommt in 30 Tagen unter VS1 (heute noch kein Konflikt)
        postAs(admin, "/api/org/units/" + t3 + "/move", Map.of("newParentId", vs1, "effectiveDate", today().plusDays(30).toString()))
                .andReturnStatus(200);
        var c = postAs(superAssigner, "/api/iam/assignments", assign(u, roleId("TOKEN_DISTRIBUTION"), vs1, true, null, null));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("SOD_5");
        assertThat(body(c.content()).get("message").asString()).contains(today().plusDays(30).toString());
        // Bis zum Stichtag befristet: zulässig
        assertThat(postAs(superAssigner, "/api/iam/assignments",
                assign(u, roleId("TOKEN_DISTRIBUTION"), vs1, true, null, today().plusDays(30))).status()).isEqualTo(201);
    }

    @Test
    void zeitlichGetrennteZuweisungenSindZulaessig() throws Exception {
        UUID u = createUser(unique("u"));
        grantRole(u, roleId("TOKEN_DISTRIBUTION"), vs1, true, today().plusDays(60), null);
        assertThat(postAs(superAssigner, "/api/iam/assignments",
                assign(u, roleId("TEAM_LEAD"), t1, false, null, today().plusDays(60))).status()).isEqualTo(201);
        UUID w = createUser(unique("w"));
        grantRole(w, roleId("TOKEN_DISTRIBUTION"), vs1, true, today().plusDays(60), null);
        assertThat(code(postAs(superAssigner, "/api/iam/assignments", assign(w, roleId("TEAM_LEAD"), t1, false, null, null))))
                .isEqualTo("SOD_5");
    }

    @Test
    void sodBerichtZeigtKuenftigeKonflikte() throws Exception {
        UUID u = createUser(unique("bericht"));
        grantRole(u, roleId("TOKEN_DISTRIBUTION"), vs1, true, today().plusDays(5), null);
        grantRole(u, roleId("TEAM_LEAD"), t1, false, today(), null);
        JsonNode report = body(getAs(admin, "/api/iam/sod-report").andReturnStatus(200));
        boolean found = false;
        for (JsonNode n : report) {
            if (n.get("userId").asString().equals(u.toString())) {
                found = true;
                assertThat(n.get("violations").get(0).get("firstDate").asString()).isEqualTo(today().plusDays(5).toString());
            }
        }
        assertThat(found).isTrue();
    }

    // ---------------- N-4 (Testuhr) ----------------

    @Test
    void rechteFolgenDerStrukturZumJeweiligenStichtag() throws Exception {
        String leader = newUserWith("LEADER", vs1, true);
        postAs(admin, "/api/org/units/" + t3 + "/move", Map.of("newParentId", vs1, "effectiveDate", today().plusDays(10).toString()))
                .andReturnStatus(200);
        assertThat(getAs(leader, "/api/org/units/" + t3 + "/history").status()).isEqualTo(403);
        clock.advanceDays(10);
        assertThat(getAs(leader, "/api/org/units/" + t3 + "/history").status()).isEqualTo(200);
        clock.reset();
        assertThat(getAs(leader, "/api/org/units/" + t3 + "/history").status()).isEqualTo(403);
    }

    @Test
    void befristeteZuweisungEndetAmStichtagAuchInLaufenderSitzung() throws Exception {
        String auditor = unique("rev");
        grantRole(createUser(auditor), roleId("AUDITOR"), null, false, today(), today().plusDays(5));
        assertThat(getAs(auditor, "/api/audit/head").status()).isEqualTo(200);
        clock.advanceDays(4);
        assertThat(getAs(auditor, "/api/audit/head").status()).isEqualTo(200);
        clock.advanceDays(1);
        assertThat(getAs(auditor, "/api/audit/head").status()).isEqualTo(403);
    }

    @Test
    void kuenftigWirksameZuweisungGiltErstAbStichtag() throws Exception {
        String auditor = unique("rev");
        grantRole(createUser(auditor), roleId("AUDITOR"), null, false, today().plusDays(3), null);
        assertThat(getAs(auditor, "/api/audit/head").status()).isEqualTo(403);
        clock.advanceDays(3);
        assertThat(getAs(auditor, "/api/audit/head").status()).isEqualTo(200);
    }
}
