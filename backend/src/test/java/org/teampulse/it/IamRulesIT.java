package org.teampulse.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.teampulse.iam.Permission;
import tools.jackson.databind.JsonNode;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Regeln der Rechtevergabe: SoD-1/2/3/5, Geltungsbereich, Rollenpflege (IAM-02/03/06, AK-IAM-5/7). */
class IamRulesIT extends AbstractIT {

    String admin, superAssigner;
    UUID type, root, vs1, vs2, t1, t3;

    @BeforeEach
    void setUp() throws Exception {
        admin = newAdmin();
        type = typeId(admin);
        root = createUnit(admin, null, type, "Wurzel");
        vs1 = createUnit(admin, root, type, "VS1");
        vs2 = createUnit(admin, root, type, "VS2");
        t1 = createUnit(admin, vs1, type, "T1");
        t3 = createUnit(admin, vs2, type, "T3");
        // Testrolle mit allen Rechten, direkt in der DB vergeben, um SoD-Regeln isoliert zu prüfen
        String key = "ALL_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_');
        UUID roleId = UUID.randomUUID();
        iam.insertRole(tenant.tenantId(), roleId, key, "Alle Rechte (Test)", null);
        iam.replaceRolePermissions(roleId, EnumSet.allOf(Permission.class));
        superAssigner = newUserWith(key, null, false);
    }

    private Map<String, Object> assignment(UUID user, String role, UUID unit, boolean inherit) {
        Map<String, Object> m = new HashMap<>();
        m.put("userId", user);
        m.put("roleId", roleId(role));
        m.put("orgUnitId", unit);
        m.put("includeDescendants", inherit);
        return m;
    }

    private Map<String, Object> assignmentRole(UUID user, UUID roleId, UUID unit, boolean inherit) {
        Map<String, Object> m = new HashMap<>();
        m.put("userId", user);
        m.put("roleId", roleId);
        m.put("orgUnitId", unit);
        m.put("includeDescendants", inherit);
        return m;
    }

    private String code(AbstractIT.Call c) throws Exception {
        return body(c.content()).get("code").asString();
    }

    @Test
    void keineSelbstzuweisung() throws Exception {
        UUID me = iam.findUserByUsername(tenant.tenantId(), admin).orElseThrow().id();
        var c = postAs(admin, "/api/iam/assignments", assignment(me, "AUDITOR", null, false));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("SELF_ASSIGNMENT");
    }

    @Test
    void keineRechteausweitung_SoD3() throws Exception {
        UUID target = createUser(unique("ziel"));
        // Organisationsadministration besitzt kein RESULT_READ ⇒ darf LEADER nicht vergeben
        var c = postAs(admin, "/api/iam/assignments", assignment(target, "LEADER", vs1, true));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("PRIVILEGE_ESCALATION");
    }

    @Test
    void vergabeNurImEigenenBereich() throws Exception {
        String scoped = newUserWith("ORG_ADMIN", vs1, true);
        UUID target = createUser(unique("ziel"));
        UUID reader = readerRole();
        assertThat(postAs(scoped, "/api/iam/assignments", assignmentRole(target, reader, vs2, false)).status())
                .isEqualTo(403);
        assertThat(postAs(scoped, "/api/iam/assignments", assignmentRole(target, reader, null, false)).status())
                .isEqualTo(403);
        assertThat(postAs(scoped, "/api/iam/assignments", assignmentRole(target, reader, t1, false)).status())
                .isEqualTo(201);
        // Rechte, die die vergebende Person nicht hat, dürfen auch im eigenen Bereich nicht vergeben werden
        assertThat(postAs(scoped, "/api/iam/assignments", assignment(target, "AUDITOR", t1, false)).status())
                .isEqualTo(409);
        // Vererbte Vergabe nur, wenn der eigene Bereich den Teilbaum abdeckt
        String flat = newUserWith("ORG_ADMIN", vs1, false);
        assertThat(postAs(flat, "/api/iam/assignments", assignmentRole(createUser(unique("z")), reader, vs1, true))
                .status()).isEqualTo(403);
    }

    @Test
    void sod1_technikUndErgebnisUnvereinbar() throws Exception {
        UUID u = createUser(unique("tech"));
        grant(u, "TECH_ADMIN", null, false);
        var c = postAs(superAssigner, "/api/iam/assignments", assignment(u, "LEADER", t1, false));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("SOD_1");
    }

    @Test
    void sod2_datenschutzkonfigurationUndErgebnisUnvereinbar() throws Exception {
        UUID u = createUser(unique("ds"));
        grant(u, "PRIVACY", null, false);
        var c = postAs(superAssigner, "/api/iam/assignments", assignment(u, "LEADER", t1, false));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("SOD_2");
    }

    @Test
    void sod5_tokenausgabeUndErgebnisBeiUeberschneidung() throws Exception {
        UUID u = createUser(unique("tok"));
        grant(u, "TOKEN_DISTRIBUTION", vs1, true);
        var c = postAs(superAssigner, "/api/iam/assignments", assignment(u, "TEAM_LEAD", t1, false));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("SOD_5");
        // Umgekehrte Reihenfolge ebenfalls
        UUID w = createUser(unique("tl"));
        grant(w, "TEAM_LEAD", t1, false);
        assertThat(code(postAs(superAssigner, "/api/iam/assignments", assignment(w, "TOKEN_DISTRIBUTION", root, true))))
                .isEqualTo("SOD_5");
        // Ohne Überschneidung zulässig
        assertThat(postAs(superAssigner, "/api/iam/assignments", assignment(u, "TEAM_LEAD", t3, false)).status())
                .isEqualTo(201);
    }

    @Test
    void sod5_deaktivierbarPerMandanteinstellung() throws Exception {
        UUID u = createUser(unique("tok"));
        grant(u, "TOKEN_DISTRIBUTION", vs1, true);
        try {
            jdbc.sql("update tenant_setting set value = 'false' where key = 'sod.tokenIssueVsResult'").update();
            assertThat(postAs(superAssigner, "/api/iam/assignments", assignment(u, "TEAM_LEAD", t1, false)).status())
                    .isEqualTo(201);
        } finally {
            jdbc.sql("update tenant_setting set value = 'true' where key = 'sod.tokenIssueVsResult'").update();
        }
        // Bericht zeigt die nun bestehende Unvereinbarkeit
        JsonNode report = body(getAs(admin, "/api/iam/sod-report").andReturnStatus(200));
        boolean found = false;
        for (JsonNode n : report) if (n.get("userId").asString().equals(u.toString())) found = true;
        assertThat(found).isTrue();
    }

    @Test
    void gueltigkeitUndDeaktivierteBenutzer() throws Exception {
        UUID u = createUser(unique("g"));
        Map<String, Object> a = assignment(u, "AUDITOR", null, false);
        a.put("validTo", today().minusDays(1).toString());
        assertThat(postAs(admin, "/api/iam/assignments", a).status()).isEqualTo(400);
        var row = iam.findUser(tenant.tenantId(), u).orElseThrow();
        iam.updateUser(tenant.tenantId(), u, row.displayName(), null, "DISABLED");
        assertThat(postAs(admin, "/api/iam/assignments", assignment(u, "AUDITOR", null, false)).status()).isEqualTo(409);
    }

    @Test
    void zukuenftigeZuweisungWirktErstAbGueltigkeit() throws Exception {
        UUID u = createUser(unique("f"));
        String name = iam.findUser(tenant.tenantId(), u).orElseThrow().username();
        Map<String, Object> a = assignment(u, "AUDITOR", null, false);
        a.put("validFrom", today().plusDays(3).toString());
        postAs(admin, "/api/iam/assignments", a).andReturnStatus(201);
        assertThat(getAs(name, "/api/audit/events").status()).isEqualTo(403);
    }

    @Test
    void widerrufEntziehtZugriff() throws Exception {
        UUID u = createUser(unique("w"));
        String name = iam.findUser(tenant.tenantId(), u).orElseThrow().username();
        JsonNode created = body(postAs(admin, "/api/iam/assignments", assignment(u, "AUDITOR", null, false))
                .andReturnStatus(201));
        assertThat(getAs(name, "/api/audit/events").status()).isEqualTo(200);
        postAs(admin, "/api/iam/assignments/" + created.get("id").asString() + "/revoke", null).andReturnStatus(204);
        assertThat(getAs(name, "/api/audit/events").status()).isEqualTo(403);
        String scoped = newUserWith("ORG_ADMIN", vs1, true);
        assertThat(postAs(scoped, "/api/iam/assignments/" + UUID.randomUUID() + "/revoke", null).status()).isEqualTo(403);
    }

    @Test
    void rollenpflege_keineSelbstausweitungUndSoDFuerInhaber() throws Exception {
        // ORG_ADMIN ist selbst gehalten ⇒ nicht änderbar
        var self = putAs(admin, "/api/iam/roles/" + roleId("ORG_ADMIN"),
                Map.of("name", "x", "permissions", java.util.List.of("ORG_READ", "SYS_OPERATE")));
        assertThat(self.status()).isEqualTo(409);
        assertThat(code(self)).isEqualTo("ROLE_SELF_EDIT");
        // Neue Rolle mit Ergebniszugriff; Inhaber vorhanden; Ergänzung um SYS_OPERATE ⇒ SoD-1 ⇒ abgelehnt
        JsonNode role = body(postAs(admin, "/api/iam/roles", Map.of("key", "R_" + UUID.randomUUID().toString()
                .substring(0, 6).toUpperCase().replace('-', '_'), "name", "Lesend", "permissions",
                java.util.List.of("RESULT_READ"))).andReturnStatus(201));
        UUID holder = createUser(unique("h"));
        iam.insertAssignment(tenant.tenantId(), new org.teampulse.iam.IamRepository.AssignmentRow(UUID.randomUUID(),
                holder, UUID.fromString(role.get("id").asString()), t1, false, today(), null, null, null, null, null, null));
        var c = putAs(admin, "/api/iam/roles/" + role.get("id").asString(),
                Map.of("name", "Lesend", "permissions", java.util.List.of("RESULT_READ", "SYS_OPERATE")));
        assertThat(c.status()).isEqualTo(409);
        assertThat(code(c)).isEqualTo("SOD_VIOLATION");
    }

    @Test
    void benutzerverwaltung() throws Exception {
        String name = unique("neu");
        JsonNode u = body(postAs(admin, "/api/iam/users", Map.of("username", name, "displayName", "Neu"))
                .andReturnStatus(201));
        assertThat(u.get("linked").asBoolean()).isFalse();
        assertThat(postAs(admin, "/api/iam/users", Map.of("username", name, "displayName", "Neu")).status())
                .isEqualTo(409);
        assertThat(postAs(admin, "/api/iam/users", Map.of("username", "Ungültig Name", "displayName", "x")).status())
                .isEqualTo(400);
        UUID me = iam.findUserByUsername(tenant.tenantId(), admin).orElseThrow().id();
        assertThat(putAs(admin, "/api/iam/users/" + me, Map.of("status", "DISABLED")).status()).isEqualTo(409);
    }
}
