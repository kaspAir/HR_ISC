package org.teampulse.it;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** N-5 / E-28: Bindungsmodus SUBJECT in produktiver Konfiguration – Identität nur vorab zugeordnet. */
@SpringBootTest(properties = {"teampulse.environment=production", "teampulse.security.binding-mode=SUBJECT"})
class SubjectModeIT extends AbstractIT {

    static RequestPostProcessor token(String sub, String issuer, String username, String email, Boolean verified) {
        return jwt().jwt(j -> {
            j.subject(sub).issuer(issuer).claim("preferred_username", username);
            if (email != null) j.claim("email", email);
            if (verified != null) j.claim("email_verified", verified);
        });
    }


    private int me(RequestPostProcessor t) throws Exception {
        return mvc.perform(get("/api/me").with(t)).andReturn().getResponse().getStatus();
    }

    @Test
    void vorabZugeordneteIdentitaetMeldetSichAn() throws Exception {
        String u = unique("subj");
        UUID id = UUID.randomUUID();
        iam.insertUserWithIdentity(tenant.tenantId(), id, u, "S", null, null, null, ISSUER, "sub-" + u);
        grant(id, "AUDITOR", null, false);
        assertThat(getAs(u, "/api/me").status()).isEqualTo(200);
    }

    @Test
    void keineErstbindungUeberBenutzernameOderEmail() throws Exception {
        String u = unique("nurname");
        UUID id = UUID.randomUUID();
        iam.insertUser(tenant.tenantId(), id, u, "N", "n@teampulse.invalid", null, null);
        grant(id, "AUDITOR", null, false);
        assertThat(me(token("x-" + u, ISSUER, u, null, null))).isEqualTo(403);
        assertThat(me(token("x-" + u, ISSUER, u, "n@teampulse.invalid", true))).isEqualTo(403);
        assertThat(iam.findUser(tenant.tenantId(), id).orElseThrow().subject()).isNull();
    }

    @Test
    void identitaetNurDurchBenutzeradministrationUndNurEinmalZuordenbar() throws Exception {
        String userAdmin = newUserWith("USER_ADMIN", null, false);
        // Testkonten benötigen im Modus SUBJECT eine vorab zugeordnete Identität
        iam.assignIdentity(tenant.tenantId(), userId(userAdmin), ISSUER, "sub-" + userAdmin);
        String orgAdmin = newOrgAdminOnly();
        iam.assignIdentity(tenant.tenantId(), userId(orgAdmin), ISSUER, "sub-" + orgAdmin);
        String neu = unique("neu");
        Map<String, Object> body = Map.of("username", neu, "displayName", "Neu", "issuer", ISSUER, "subject", "sub-" + neu);
        assertThat(postAs(orgAdmin, "/api/iam/users", body).status()).isEqualTo(403);
        postAs(userAdmin, "/api/iam/users", body).andReturnStatus(201);
        grant(userId(neu), "AUDITOR", null, false);
        assertThat(getAs(neu, "/api/me").status()).isEqualTo(200);
        // Doppelte Identität und Änderung einer bestehenden Bindung werden abgelehnt (US-313)
        assertThat(postAs(userAdmin, "/api/iam/users", Map.of("username", unique("dup"), "displayName", "D",
                "issuer", ISSUER, "subject", "sub-" + neu)).status()).isEqualTo(409);
        var locked = putAs(userAdmin, "/api/iam/users/" + userId(neu), Map.of("issuer", ISSUER, "subject", "anders"));
        assertThat(locked.status()).isEqualTo(409);
        assertThat(body(locked.content()).get("code").asString()).isEqualTo("BINDING_LOCKED");
        // Nachträgliche Zuordnung bei ungebundenem Konto
        String spaet = unique("spaet");
        createUser(spaet);
        grant(userId(spaet), "AUDITOR", null, false);
        assertThat(getAs(spaet, "/api/me").status()).isEqualTo(403);
        putAs(userAdmin, "/api/iam/users/" + userId(spaet), Map.of("issuer", ISSUER, "subject", "sub-" + spaet))
                .andReturnStatus(200);
        assertThat(getAs(spaet, "/api/me").status()).isEqualTo(200);
    }
}
