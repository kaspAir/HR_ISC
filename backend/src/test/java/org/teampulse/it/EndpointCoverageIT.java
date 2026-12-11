package org.teampulse.it;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.teampulse.web.PublicEndpoint;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * B-003: Prüft ALLE zur Laufzeit registrierten API-Endpunkte (nicht nur eine Liste im Test):
 * – jeder Handler liegt in einer @RestController-Klasse (vom Aspekt erfasst),
 * – ohne Anmeldung ⇒ 401 (ausser @PublicEndpoint),
 * – angemeldet, aber ohne jede Zuweisung ⇒ niemals 2xx/5xx (403 bzw. 400 bei ungültigem Inhalt),
 * – und dabei werden keinerlei Daten verändert.
 */
class EndpointCoverageIT extends AbstractIT {

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping mappings;

    /** Endpunkte, die bewusst nur eine Anmeldung, aber kein Recht verlangen (eigene Angaben). */
    static final java.util.Set<String> AUTHENTICATED_ONLY = java.util.Set.of("GET /api/me");

    record Endpoint(HttpMethod method, String path, HandlerMethod handler) {
    }

    private List<Endpoint> apiEndpoints() {
        List<Endpoint> result = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> e : mappings.getHandlerMethods().entrySet()) {
            for (String pattern : e.getKey().getPatternValues()) {
                if (!pattern.startsWith("/api/") || pattern.startsWith("/api/test-only/")) continue;
                var methods = e.getKey().getMethodsCondition().getMethods();
                for (var m : methods) {
                    result.add(new Endpoint(HttpMethod.valueOf(m.name()), pattern, e.getValue()));
                }
            }
        }
        return result;
    }

    private MockHttpServletRequestBuilder build(Endpoint e) {
        String path = e.path().replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
        if (path.endsWith("/users/lookup")) path += "?username=admin";
        var b = request(e.method(), path);
        if (e.method() == HttpMethod.POST || e.method() == HttpMethod.PUT) {
            b.contentType(MediaType.APPLICATION_JSON).content("{}");
        }
        return b;
    }

    private long count(String table) {
        return jdbc.sql("select count(*) from " + table).query(Long.class).single();
    }

    @Test
    void alleEndpunkteSindErfasstUndVerweigernOhneBerechtigung() throws Exception {
        List<Endpoint> endpoints = apiEndpoints();
        assertThat(endpoints).hasSizeGreaterThan(20);
        String nobody = unique("ohne-rechte");
        createUser(nobody); // Konto ohne jede Rollenzuweisung
        assertThat(getAs(nobody, "/api/me").status()).isEqualTo(200); // Bindung erfolgt

        String[] tables = {"org_unit_type", "org_unit", "org_unit_version", "user_account", "role", "role_permission",
                "role_assignment", "audit_event", "tenant_setting"};
        Map<String, Long> before = new java.util.HashMap<>();
        for (String t : tables) before.put(t, count(t));

        List<String> problems = new ArrayList<>();
        for (Endpoint e : endpoints) {
            Class<?> type = e.handler().getBeanType();
            if (!type.isAnnotationPresent(RestController.class)) {
                problems.add(e + ": Klasse nicht mit @RestController annotiert (Aspekt würde nicht greifen)");
            }
            boolean isPublic = e.handler().hasMethodAnnotation(PublicEndpoint.class);
            int anon = mvc.perform(build(e)).andReturn().getResponse().getStatus();
            if (!isPublic && anon != 401) problems.add(e.method() + " " + e.path() + " ohne Anmeldung: " + anon);
            if (isPublic) continue;
            int status = mvc.perform(build(e).with(as(nobody))).andReturn().getResponse().getStatus();
            boolean authOnly = AUTHENTICATED_ONLY.contains(e.method() + " " + e.path());
            if (authOnly ? status != 200 : (status != 403 && status != 400)) {
                problems.add(e.method() + " " + e.path() + " ohne Berechtigung: " + status);
            }
        }
        for (String t : tables) {
            if (!t.equals("audit_event") && !t.equals("user_account")) {
                if (!before.get(t).equals(count(t))) problems.add("Tabelle " + t + " wurde verändert");
            }
        }
        // audit_event/user_account dürfen sich nur durch parallel laufende Tests ändern – hier läuft keiner
        if (!before.get("audit_event").equals(count("audit_event"))) problems.add("audit_event wurde verändert");
        System.out.println("Endpunktabdeckung: " + endpoints.size() + " Endpunkte geprüft, " + problems.size() + " Befunde");
        assertThat(problems).isEmpty();
    }

    @Test
    void endpunktOhnePruefungWirdTrotzRechtenBlockiert() throws Exception {
        String admin = newAdmin();
        assertThat(getAs(admin, "/api/test-only/unchecked").status()).isEqualTo(500);
    }
}
