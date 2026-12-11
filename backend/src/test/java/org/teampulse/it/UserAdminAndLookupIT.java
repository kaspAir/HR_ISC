package org.teampulse.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * N-6 / E-30 / E-30a: Globale Kontoverwaltung nur mit mandantenweitem IAM_USER_ADMIN, getrennt von der Rollenvergabe.
 * N-7: Exakte Benutzersuche – keine Wildcards/Teilsuche, Minimalantwort, Protokollierung, Abfragebegrenzung.
 * Alle Prüfungen über direkte API-Aufrufe.
 */
class UserAdminAndLookupIT extends AbstractIT {

    String orgAdmin, userAdmin;
    UUID target;

    @BeforeEach
    void setUp() {
        orgAdmin = newOrgAdminOnly();
        userAdmin = newUserWith("USER_ADMIN", null, false);
        target = createUser(unique("ziel"));
        grant(target, "AUDITOR", null, false);
    }

    private Map<String, Object> m(Object... kv) {
        Map<String, Object> r = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) r.put((String) kv[i], kv[i + 1]);
        return r;
    }

    @Test
    void rollenvergabeOhneBenutzeradministrationVerwaltetKeineKonten() throws Exception {
        assertThat(putAs(orgAdmin, "/api/iam/users/" + target, m("status", "DISABLED")).status()).isEqualTo(403);
        assertThat(putAs(orgAdmin, "/api/iam/users/" + target, m("email", "x@teampulse.invalid")).status()).isEqualTo(403);
        assertThat(putAs(orgAdmin, "/api/iam/users/" + target, m("issuer", ISSUER, "subject", "s")).status()).isEqualTo(403);
        assertThat(postAs(orgAdmin, "/api/iam/users", m("username", unique("n"), "displayName", "N", "email", "n@teampulse.invalid"))
                .status()).isEqualTo(403);
        // Anzeigename bleibt für mandantenweite Rollenvergabe änderbar
        assertThat(putAs(orgAdmin, "/api/iam/users/" + target, m("displayName", "Neu")).status()).isEqualTo(200);
        // E-Mail wird nicht ausgeliefert
        jdbc.sql("update user_account set email = 'geheim@teampulse.invalid' where id = :id").param("id", target).update();
        for (JsonNode n : body(getAs(orgAdmin, "/api/iam/users").andReturnStatus(200))) {
            if (n.get("id").asString().equals(target.toString())) {
                assertThat(n.get("email").isNull()).isTrue();
                assertThat(n.get("administrable").asBoolean()).isFalse();
            }
        }
        assertThat(iam.findUser(tenant.tenantId(), target).orElseThrow().status()).isEqualTo("ACTIVE");
    }

    @Test
    void benutzeradministrationVerwaltetKontenAberVergibtKeineRollen() throws Exception {
        putAs(userAdmin, "/api/iam/users/" + target, m("status", "DISABLED")).andReturnStatus(200);
        assertThat(iam.findUser(tenant.tenantId(), target).orElseThrow().status()).isEqualTo("DISABLED");
        putAs(userAdmin, "/api/iam/users/" + target, m("status", "ACTIVE")).andReturnStatus(200);
        putAs(userAdmin, "/api/iam/users/" + target, m("email", "neu@teampulse.invalid")).andReturnStatus(200);
        boolean seen = false;
        for (JsonNode n : body(getAs(userAdmin, "/api/iam/users").andReturnStatus(200))) {
            if (n.get("id").asString().equals(target.toString())) {
                seen = true;
                assertThat(n.get("email").asString()).isEqualTo("neu@teampulse.invalid");
                assertThat(n.get("administrable").asBoolean()).isTrue();
            }
        }
        assertThat(seen).isTrue();
        assertThat(postAs(userAdmin, "/api/iam/assignments", m("userId", target, "roleId", roleId("AUDITOR"),
                "includeDescendants", false)).status()).isEqualTo(403);
        assertThat(getAs(userAdmin, "/api/iam/roles").status()).isEqualTo(403);
    }

    @Test
    void bestehendeBindungUnveraenderlich() throws Exception {
        String u = unique("gebunden");
        createUser(u);
        grant(userId(u), "AUDITOR", null, false);
        getAs(u, "/api/me").andReturnStatus(200); // Erstbindung (Entwicklungsmodus)
        var c = putAs(userAdmin, "/api/iam/users/" + userId(u), m("issuer", ISSUER, "subject", "fremd"));
        assertThat(c.status()).isEqualTo(409);
        assertThat(body(c.content()).get("code").asString()).isEqualTo("BINDING_LOCKED");
    }

    @Test
    void bindungsfristNurDurchBenutzeradministrationErneuert() throws Exception {
        var before = iam.findUser(tenant.tenantId(), target).orElseThrow().linkExpiresAt();
        putAs(orgAdmin, "/api/iam/users/" + target, m("displayName", "Nur Name")).andReturnStatus(200);
        assertThat(iam.findUser(tenant.tenantId(), target).orElseThrow().linkExpiresAt()).isEqualTo(before);
        putAs(userAdmin, "/api/iam/users/" + target, m("status", "ACTIVE")).andReturnStatus(200);
        assertThat(iam.findUser(tenant.tenantId(), target).orElseThrow().linkExpiresAt()).isNotNull();
    }

    // ---------------- N-7 ----------------

    @Test
    void sucheOhneWildcardsUndTeilsuche() throws Exception {
        String name = iam.findUser(tenant.tenantId(), target).orElseThrow().username();
        for (String q : new String[]{"%", name.substring(0, 4) + "%", "*", name + "*", "", " ", "a b", "x'--"}) {
            assertThat(getAs(orgAdmin, "/api/iam/users/lookup?username=" + java.net.URLEncoder.encode(q, "UTF-8")).status())
                    .as("Eingabe «" + q + "»").isEqualTo(400);
        }
        // Teilstring ist gültig formatiert, findet aber nichts (keine Präfixsuche)
        assertThat(getAs(orgAdmin, "/api/iam/users/lookup?username=" + name.substring(0, name.length() - 2)).status()).isEqualTo(404);
        assertThat(getAs(orgAdmin, "/api/iam/users/lookup?username=" + name.replace('-', '_')).status()).isEqualTo(404);
        JsonNode r = body(getAs(orgAdmin, "/api/iam/users/lookup?username=" + name.toUpperCase()).andReturnStatus(200));
        java.util.Set<String> fields = new java.util.TreeSet<>();
        r.propertyNames().forEach(fields::add);
        assertThat(fields).containsExactly("displayName", "id", "username");
    }

    @Test
    void suchenWerdenMinimalProtokolliert() throws Exception {
        String searcher = newOrgAdminOnly();
        String name = iam.findUser(tenant.tenantId(), target).orElseThrow().username();
        getAs(searcher, "/api/iam/users/lookup?username=" + name).andReturnStatus(200);
        getAs(searcher, "/api/iam/users/lookup?username=" + unique("niemand")).andReturnStatus(404);
        var rows = jdbc.sql("select object_id, details_json from audit_event where action = 'USER_LOOKUP' and actor_user_id = :a order by seq")
                .param("a", userId(searcher)).query((rs, i) -> rs.getString(1) + "|" + rs.getString(2)).list();
        assertThat(rows).containsExactly(target + "|{\"found\":true}", "null|{\"found\":false}");
        // Keine Suchbegriffe oder Personendaten im Audit
        assertThat(String.join(",", rows)).doesNotContain(name);
    }

    @Test
    void abfragebegrenzung() throws Exception {
        String searcher = newOrgAdminOnly();
        String name = iam.findUser(tenant.tenantId(), target).orElseThrow().username();
        for (int i = 0; i < 30; i++) {
            assertThat(getAs(searcher, "/api/iam/users/lookup?username=" + name).status()).isEqualTo(200);
        }
        var c = getAs(searcher, "/api/iam/users/lookup?username=" + name);
        assertThat(c.status()).isEqualTo(429);
        // Andere Personen sind nicht betroffen
        assertThat(getAs(orgAdmin, "/api/iam/users/lookup?username=" + name).status()).isEqualTo(200);
    }
}
