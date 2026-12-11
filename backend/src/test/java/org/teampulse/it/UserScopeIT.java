package org.teampulse.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B-001: Bereichsbezogene Sichtbarkeit und Verwaltung globaler Benutzerkonten – zwei organisatorisch
 * getrennte Bereiche A und B mit je einer eingeschränkten Organisationsadministration.
 */
class UserScopeIT extends AbstractIT {

    UUID bereichA, bereichB, teamA, teamB, reader;
    String adminA, adminB, tenantAdmin;
    UUID userA, userB, userShared, userTenant;

    @BeforeEach
    void setUp() throws Exception {
        tenantAdmin = newAdmin();
        UUID type = typeId(tenantAdmin);
        UUID root = createUnit(tenantAdmin, null, type, "Wurzel");
        bereichA = createUnit(tenantAdmin, root, type, "Bereich A");
        bereichB = createUnit(tenantAdmin, root, type, "Bereich B");
        teamA = createUnit(tenantAdmin, bereichA, type, "Team A1");
        teamB = createUnit(tenantAdmin, bereichB, type, "Team B1");
        adminA = newUserWith("ORG_ADMIN", bereichA, true);
        adminB = newUserWith("ORG_ADMIN", bereichB, true);
        reader = readerRole();
        userA = createUser(unique("a"));
        grantRole(userA, reader, teamA, false);
        userB = createUser(unique("b"));
        grantRole(userB, reader, teamB, false);
        userShared = createUser(unique("ab"));
        grantRole(userShared, reader, teamA, false);
        grantRole(userShared, reader, teamB, false);
        userTenant = createUser(unique("t"));
        grant(userTenant, "AUDITOR", null, false);
        jdbc.sql("update user_account set email = 'geheim@teampulse.invalid' where id = :id").param("id", userShared).update();
    }

    private void grantRole(UUID user, UUID roleId, UUID unit, boolean inherit) {
        iam.insertAssignment(tenant.tenantId(), new org.teampulse.iam.IamRepository.AssignmentRow(UUID.randomUUID(),
                user, roleId, unit, inherit, today(), null, null, null, null, null, null));
    }

    private Map<String, JsonNode> list(String user) throws Exception {
        Map<String, JsonNode> m = new HashMap<>();
        for (JsonNode n : body(getAs(user, "/api/iam/users").andReturnStatus(200))) m.put(n.get("id").asString(), n);
        return m;
    }

    private Map<String, Object> update(String status) {
        Map<String, Object> m = new HashMap<>();
        m.put("displayName", "Geändert");
        m.put("status", status);
        return m;
    }

    @Test
    void eingeschraenkteAdministrationSiehtNurEigenenBereich() throws Exception {
        Map<String, JsonNode> seenA = list(adminA);
        assertThat(seenA).containsKeys(userA.toString(), userShared.toString());
        assertThat(seenA).doesNotContainKeys(userB.toString(), userTenant.toString());
        Map<String, JsonNode> seenB = list(adminB);
        assertThat(seenB).containsKeys(userB.toString(), userShared.toString());
        assertThat(seenB).doesNotContainKeys(userA.toString(), userTenant.toString());
        // Mandantenweit: alles
        assertThat(list(tenantAdmin)).containsKeys(userA.toString(), userB.toString(), userShared.toString(), userTenant.toString());
    }

    @Test
    void gemeinsamesKontoSichtbarAberNichtVerwaltbarUndOhneEmail() throws Exception {
        JsonNode shared = list(adminA).get(userShared.toString());
        assertThat(shared.get("manageable").asBoolean()).isFalse();
        assertThat(shared.get("email").isNull()).isTrue();
        assertThat(list(tenantAdmin).get(userShared.toString()).get("email").asString()).isEqualTo("geheim@teampulse.invalid");
        assertThat(list(adminA).get(userA.toString()).get("manageable").asBoolean()).isTrue();
    }

    @Test
    void fremdeKontenWederAendernNochDeaktivieren() throws Exception {
        for (UUID u : new UUID[]{userB, userShared, userTenant}) {
            assertThat(putAs(adminA, "/api/iam/users/" + u, update("DISABLED")).status()).as(u.toString()).isEqualTo(403);
            assertThat(putAs(adminA, "/api/iam/users/" + u, update("ACTIVE")).status()).as(u.toString()).isEqualTo(403);
        }
        assertThat(iam.findUser(tenant.tenantId(), userB).orElseThrow().status()).isEqualTo("ACTIVE");
        assertThat(iam.findUser(tenant.tenantId(), userB).orElseThrow().displayName()).doesNotContain("Geändert");
        // Unbekanntes Konto: keine Existenzauskunft für eingeschränkte Personen
        assertThat(putAs(adminA, "/api/iam/users/" + UUID.randomUUID(), update("ACTIVE")).status()).isEqualTo(403);
        // Angepasst an E-30 (Zwischenreview): Auch im eigenen Bereich keine Deaktivierung durch die
        // Bereichsadministration – nur der Anzeigename vollständig verwalteter Konten ist änderbar.
        assertThat(putAs(adminA, "/api/iam/users/" + userA, update("DISABLED")).status()).isEqualTo(403);
        assertThat(putAs(adminA, "/api/iam/users/" + userA, Map.of("displayName", "Neu A")).status()).isEqualTo(200);
        assertThat(putAs(adminA, "/api/iam/users/" + userShared, Map.of("displayName", "Neu AB")).status()).isEqualTo(403);
        // Mandantenweite Benutzeradministration: erlaubt
        assertThat(putAs(tenantAdmin, "/api/iam/users/" + userShared, update("ACTIVE")).status()).isEqualTo(200);
    }

    @Test
    void neuErfassteKontenVerwaltetNurDieErfassendePerson() throws Exception {
        JsonNode created = body(postAs(adminA, "/api/iam/users",
                Map.of("username", unique("neu-a"), "displayName", "Neu A")).andReturnStatus(201));
        String id = created.get("id").asString();
        assertThat(list(adminA)).containsKey(id);
        assertThat(list(adminB)).doesNotContainKey(id);
        assertThat(putAs(adminB, "/api/iam/users/" + id, update("DISABLED")).status()).isEqualTo(403);
        assertThat(putAs(adminA, "/api/iam/users/" + id, update("ACTIVE")).status()).isEqualTo(200);
    }

    @Test
    void bereichsbezogeneZuweisungAnFremdesKontoUeberExakteSuche() throws Exception {
        String nameB = iam.findUser(tenant.tenantId(), userB).orElseThrow().username();
        JsonNode found = body(getAs(adminA, "/api/iam/users/lookup?username=" + nameB).andReturnStatus(200));
        // Angepasst an N-7: Minimalantwort ohne Status, Bindungsstand und E-Mail
        java.util.Set<String> fields = new java.util.TreeSet<>();
        found.propertyNames().forEach(fields::add);
        assertThat(fields).containsExactly("displayName", "id", "username");
        assertThat(getAs(adminA, "/api/iam/users/lookup?username=" + unique("gibtsnicht")).status()).isEqualTo(404);
        // Zuweisung im eigenen Bereich A an das Konto aus B ist zulässig (Matrixorganisation)
        Map<String, Object> a = new HashMap<>();
        a.put("userId", userB);
        a.put("roleId", reader);
        a.put("orgUnitId", teamA);
        a.put("includeDescendants", false);
        postAs(adminA, "/api/iam/assignments", a).andReturnStatus(201);
        // Danach sichtbar, aber weiterhin nicht verwaltbar
        JsonNode b = list(adminA).get(userB.toString());
        assertThat(b).isNotNull();
        assertThat(b.get("manageable").asBoolean()).isFalse();
        // Zuweisungen von B: Bereich A sieht nur die eigene
        Set<String> units = new HashSet<>();
        for (JsonNode n : body(getAs(adminA, "/api/iam/assignments?userId=" + userB).andReturnStatus(200)))
            units.add(n.get("orgUnitId").asString());
        assertThat(units).containsExactly(teamA.toString());
        // Zuweisung im fremden Bereich B weder vergeben noch widerrufen
        a.put("orgUnitId", teamB);
        assertThat(postAs(adminA, "/api/iam/assignments", a).status()).isEqualTo(403);
        UUID assignmentB = iam.listAssignmentsOfUser(tenant.tenantId(), userB).stream()
                .filter(x -> teamB.equals(x.orgUnitId())).findFirst().orElseThrow().id();
        assertThat(postAs(adminA, "/api/iam/assignments/" + assignmentB + "/revoke", null).status()).isEqualTo(403);
        assertThat(iam.findAssignment(tenant.tenantId(), assignmentB).orElseThrow().revokedAt()).isNull();
    }

    @Test
    void vererbteZuweisungNurMitTeilbaumrechtWiderrufbar() throws Exception {
        UUID u = createUser(unique("v"));
        grantRole(u, reader, bereichA, true);
        String flatAdmin = newUserWith("ORG_ADMIN", bereichA, false);
        UUID id = iam.listAssignmentsOfUser(tenant.tenantId(), u).get(0).id();
        assertThat(postAs(flatAdmin, "/api/iam/assignments/" + id + "/revoke", null).status()).isEqualTo(403);
        assertThat(postAs(adminA, "/api/iam/assignments/" + id + "/revoke", null).status()).isEqualTo(204);
    }

    @Test
    void verschiebenErfordertRechtAufGanzemTeilbaum() throws Exception {
        String flatAdmin = newUserWith("ORG_ADMIN", bereichA, false);
        grant(iam.findUserByUsername(tenant.tenantId(), flatAdmin).orElseThrow().id(), "ORG_ADMIN", bereichB, false);
        // bereichA hat das Kind teamA, auf dem flatAdmin kein Recht hat
        assertThat(postAs(flatAdmin, "/api/org/units/" + bereichA + "/move", Map.of("newParentId", bereichB)).status())
                .isEqualTo(403);
        // Mit Teilbaumrecht erlaubt (adminA hat kein Recht auf das Ziel B ⇒ ebenfalls 403)
        assertThat(postAs(adminA, "/api/org/units/" + teamA + "/move", Map.of("newParentId", bereichB)).status())
                .isEqualTo(403);
        assertThat(org.openVersion(tenant.tenantId(), bereichA).orElseThrow().parentId()).isNotEqualTo(bereichB);
    }
}
