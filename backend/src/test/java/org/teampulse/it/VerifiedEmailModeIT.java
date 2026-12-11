package org.teampulse.it;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/** N-5 / E-28: Bindungsmodus VERIFIED_EMAIL in produktiver Konfiguration. */
@SpringBootTest(properties = {"teampulse.environment=production", "teampulse.security.binding-mode=VERIFIED_EMAIL"})
class VerifiedEmailModeIT extends AbstractIT {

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

    private String prepared(String email) {
        String u = unique("mail");
        UUID id = UUID.randomUUID();
        iam.insertUser(tenant.tenantId(), id, u, "M", email, null, null);
        grant(id, "AUDITOR", null, false);
        return u;
    }

    @Test
    void ohneErfassteEmailKeineBindung() throws Exception {
        String u = prepared(null);
        assertThat(me(token("s-" + u, ISSUER, u, u + "@teampulse.invalid", true))).isEqualTo(403);
    }

    @Test
    void verifizierteGleicheEmailDesVertrauenswuerdigenAusstellers() throws Exception {
        String u = prepared("p@teampulse.invalid");
        assertThat(me(token("s-" + u, "http://fremder-idp/realms/x", u, "p@teampulse.invalid", true))).isEqualTo(403);
        assertThat(me(token("s-" + u, ISSUER, u, "p@teampulse.invalid", false))).isEqualTo(403);
        assertThat(me(token("s-" + u, ISSUER, u, "p@teampulse.invalid", true))).isEqualTo(200);
    }
}
