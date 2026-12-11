package org.teampulse.it;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** B-002: Erstbindung vorab erfasster Konten an die OIDC-Identität – Negativtests gegen Kontoübernahme. */
class AccountLinkingIT extends AbstractIT {

    private RequestPostProcessor token(String sub, String issuer, String username, String email, Boolean verified) {
        return jwt().jwt(j -> {
            j.subject(sub).issuer(issuer).claim("preferred_username", username);
            if (email != null) j.claim("email", email);
            if (verified != null) j.claim("email_verified", verified);
        });
    }

    private int me(RequestPostProcessor t) throws Exception {
        return mvc.perform(get("/api/me").with(t)).andReturn().getResponse().getStatus();
    }

    private String subjectOf(String username) {
        return iam.findUserByUsername(tenant.tenantId(), username).orElseThrow().subject();
    }

    private String prepared(String email, java.time.Instant deadline) {
        String u = unique("bind");
        UUID id = UUID.randomUUID();
        iam.insertUser(tenant.tenantId(), id, u, "Bindung", email, null, deadline);
        grant(id, "AUDITOR", null, false);
        return u;
    }

    @Test
    void bereitsGebundenesKontoNichtUebernehmbar() throws Exception {
        String echt = unique("echt");
        String u = prepared(null, null);
        assertThat(me(token(echt, ISSUER, u, null, null))).isEqualTo(200);
        assertThat(me(token(unique("angreifer"), ISSUER, u, null, null))).isEqualTo(403);
        // gleicher sub, aber anderer Aussteller ⇒ ebenfalls keine Übernahme
        assertThat(me(token(echt, "http://anderer-idp/realms/x", u, null, null))).isEqualTo(403);
        assertThat(subjectOf(u)).isEqualTo(echt);
    }

    @Test
    void deaktiviertesKontoWirdNichtGebunden() throws Exception {
        String sub = unique("sub");
        String u = prepared(null, null);
        var row = iam.findUserByUsername(tenant.tenantId(), u).orElseThrow();
        iam.updateUser(tenant.tenantId(), row.id(), row.displayName(), null, "DISABLED");
        assertThat(me(token(sub, ISSUER, u, null, null))).isEqualTo(403);
        assertThat(subjectOf(u)).isNull();
    }

    @Test
    void abgelaufeneBindungsfristVerhindertBindungUndWirdDurchVerwaltungErneuert() throws Exception {
        String sub = unique("sub");
        String u = prepared(null, java.time.Instant.now().minusSeconds(60));
        assertThat(me(token(sub, ISSUER, u, null, null))).isEqualTo(403);
        assertThat(subjectOf(u)).isNull();
        String admin = newAdmin();
        UUID id = iam.findUserByUsername(tenant.tenantId(), u).orElseThrow().id();
        putAs(admin, "/api/iam/users/" + id, Map.of("status", "ACTIVE")).andReturnStatus(200);
        assertThat(me(token(sub, ISSUER, u, null, null))).isEqualTo(200);
    }

    @Test
    void neueKontenErhaltenBindungsfrist() throws Exception {
        String admin = newAdmin();
        String u = unique("frist");
        postAs(admin, "/api/iam/users", Map.of("username", u, "displayName", "Frist")).andReturnStatus(201);
        var row = iam.findUserByUsername(tenant.tenantId(), u).orElseThrow();
        assertThat(row.linkExpiresAt()).isAfter(java.time.Instant.now().plusSeconds(13 * 86400));
        assertThat(row.createdBy()).isNotNull();
    }

    @Test
    void erfassteEmailMussVerifiziertUndGleichSein() throws Exception {
        String s1 = unique("s1");
        String u = prepared("person@teampulse.invalid", null);
        assertThat(me(token(s1, ISSUER, u, null, null))).isEqualTo(403);
        assertThat(me(token(s1, ISSUER, u, "andere@teampulse.invalid", true))).isEqualTo(403);
        assertThat(me(token(s1, ISSUER, u, "person@teampulse.invalid", false))).isEqualTo(403);
        assertThat(subjectOf(u)).isNull();
        assertThat(me(token(s1, ISSUER, u, "PERSON@teampulse.invalid", true))).isEqualTo(200);
        assertThat(subjectOf(u)).isEqualTo(s1);
    }

    @Test
    void gleichzeitigeErstanmeldungenBindenGenauEinmal() throws Exception {
        String u = prepared(null, null);
        String prefix = unique("parallel") + "-";
        int n = 8;
        CountDownLatch start = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(n);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            String sub = prefix + i;
            Callable<Integer> c = () -> {
                start.await();
                return me(token(sub, ISSUER, u, null, null));
            };
            results.add(pool.submit(c));
        }
        start.countDown();
        int ok = 0;
        for (var f : results) if (f.get() == 200) ok++;
        pool.shutdown();
        String bound = subjectOf(u);
        assertThat(bound).startsWith(prefix);
        // Nur die gebundene Identität hat Zugang; alle anderen werden abgewiesen
        assertThat(ok).isEqualTo(1);
        assertThat(me(token(bound, ISSUER, u, null, null))).isEqualTo(200);
        long links = jdbc.sql("select count(*) from audit_event where action = 'USER_LINKED' and object_id = :id")
                .param("id", iam.findUserByUsername(tenant.tenantId(), u).orElseThrow().id().toString())
                .query(Long.class).single();
        assertThat(links).isEqualTo(1);
    }

    @Test
    void tokenOhneBenutzernameOderUnbekannterNameAbgewiesen() throws Exception {
        String sub = unique("sub");
        assertThat(mvc.perform(get("/api/me").with(jwt().jwt(j -> j.subject(sub).issuer(ISSUER))))
                .andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(me(token(sub, ISSUER, unique("unbekannt"), null, null))).isEqualTo(403);
    }
}
