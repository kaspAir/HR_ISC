package org.teampulse.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** Serverseitige Berechtigungsprüfung, Vererbung, Kontobindung (IAM-02…05, IAM-08, AK-IAM-3/4). */
class AuthorizationIT extends AbstractIT {

    String admin;
    UUID type, root, vs, team, other;

    @BeforeEach
    void setUp() throws Exception {
        admin = newAdmin();
        type = typeId(admin);
        root = createUnit(admin, null, type, "Wurzel");
        vs = createUnit(admin, root, type, "VS");
        team = createUnit(admin, vs, type, "Team");
        other = createUnit(admin, root, type, "Anderer Bereich");
    }

    private Set<String> visibleIds(String user) throws Exception {
        Set<String> ids = new HashSet<>();
        for (JsonNode n : body(getAs(user, "/api/org/units").andReturnStatus(200))) ids.add(n.get("id").asString());
        return ids;
    }

    @Test
    void vererbteLeseberechtigungZeigtNurTeilbaum() throws Exception {
        String leader = newUserWith("LEADER", vs, true);
        Set<String> ids = visibleIds(leader);
        assertThat(ids).containsExactlyInAnyOrder(vs.toString(), team.toString());
    }

    @Test
    void nichtVererbteBerechtigungZeigtNurEinheitSelbst() throws Exception {
        String leader = newUserWith("LEADER", vs, false);
        assertThat(visibleIds(leader)).containsExactly(vs.toString());
        assertThat(getAs(leader, "/api/org/units/" + team + "/history").status()).isEqualTo(403);
    }

    @Test
    void mehrereZuweisungenWerdenVereinigt() throws Exception {
        UUID uid = createUser(unique("multi"));
        String u = iam.findUser(tenant.tenantId(), uid).orElseThrow().username();
        grant(uid, "LEADER", team, false);
        grant(uid, "LEADER", other, false);
        assertThat(visibleIds(u)).containsExactlyInAnyOrder(team.toString(), other.toString());
    }

    @Test
    void bearbeitenAusserhalbDesBereichsVerweigert() throws Exception {
        String scopedAdmin = newUserWith("ORG_ADMIN", vs, true);
        assertThat(putAs(scopedAdmin, "/api/org/units/" + team, Map.of("typeId", type, "name", "Team")).status())
                .isEqualTo(200);
        assertThat(putAs(scopedAdmin, "/api/org/units/" + other, Map.of("typeId", type, "name", "x")).status())
                .isEqualTo(403);
        // Verschieben aus dem eigenen Bereich hinaus erfordert Recht am Ziel
        assertThat(postAs(scopedAdmin, "/api/org/units/" + team + "/move", Map.of("newParentId", other)).status())
                .isEqualTo(403);
        // Wurzeleinheiten nur mandantenweit
        assertThat(postAs(scopedAdmin, "/api/org/units", Map.of("typeId", type, "name", "Wurzel 2")).status())
                .isEqualTo(403);
        // OE-Typen nur mandantenweit
        assertThat(postAs(scopedAdmin, "/api/org/types", Map.of("key", "XX_YY", "labelDe", "x")).status())
                .isEqualTo(403);
    }

    @Test
    void unbekannteObjekteVerratenKeineExistenz() throws Exception {
        String leader = newUserWith("LEADER", vs, true);
        assertThat(getAs(leader, "/api/org/units/" + UUID.randomUUID() + "/history").status()).isEqualTo(403);
        assertThat(getAs(leader, "/api/org/units/" + other + "/history").status()).isEqualTo(403);
        assertThat(getAs(admin, "/api/org/units/" + UUID.randomUUID() + "/history").status()).isEqualTo(404);
    }

    @Test
    void technischeAdministrationOhneFachzugriff() throws Exception {
        String tech = newUserWith("TECH_ADMIN", null, false);
        assertThat(getAs(tech, "/api/org/units").status()).isEqualTo(403);
        assertThat(getAs(tech, "/api/iam/users").status()).isEqualTo(403);
        assertThat(getAs(tech, "/api/audit/events").status()).isEqualTo(403);
    }

    @Test
    void revisionLiestAberAendertNicht() throws Exception {
        String auditor = newUserWith("AUDITOR", null, false);
        assertThat(getAs(auditor, "/api/audit/events").status()).isEqualTo(200);
        assertThat(getAs(auditor, "/api/org/units").status()).isEqualTo(200);
        assertThat(putAs(auditor, "/api/org/units/" + team, Map.of("typeId", type, "name", "x")).status()).isEqualTo(403);
    }

    @Test
    void unbekanntesKontoUndDeaktiviertesKontoVerweigert() throws Exception {
        assertThat(getAs(unique("niemand"), "/api/me").status()).isEqualTo(403);
        String u = newUserWith("AUDITOR", null, false);
        var row = iam.findUserByUsername(tenant.tenantId(), u).orElseThrow();
        iam.updateUser(tenant.tenantId(), row.id(), row.displayName(), null, "DISABLED");
        assertThat(getAs(u, "/api/me").status()).isEqualTo(403);
    }

    @Test
    void kontobindungBeimErstenLoginUndKeineUebernahme() throws Exception {
        String u = newUserWith("AUDITOR", null, false);
        assertThat(getAs(u, "/api/me").status()).isEqualTo(200);
        var row = iam.findUserByUsername(tenant.tenantId(), u).orElseThrow();
        assertThat(row.subject()).isEqualTo("sub-" + u);
        // Andere Identität mit gleichem Benutzernamen wird abgewiesen
        int status = mvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject("fremd").issuer(ISSUER)
                .claim("preferred_username", u)))).andReturn().getResponse().getStatus();
        assertThat(status).isEqualTo(403);
    }

    @Test
    void meLiefertWirksameRechte() throws Exception {
        String leader = newUserWith("LEADER", vs, true);
        JsonNode me = body(getAs(leader, "/api/me").andReturnStatus(200));
        assertThat(me.get("username").asString()).isEqualTo(leader);
        assertThat(me.get("grants").get(0).get("orgUnitId").asString()).isEqualTo(vs.toString());
        assertThat(me.get("grants").get(0).get("includeDescendants").asBoolean()).isTrue();
    }

    @Test
    void oeffentlicherEndpunktOhneAnmeldung() throws Exception {
        assertThat(getAs(null, "/api/public/info").status()).isEqualTo(200);
        assertThat(getAs(null, "/actuator/health").status()).isEqualTo(200);
        assertThat(getAs(null, "/actuator/env").status()).isIn(401, 403, 404);
    }
}
