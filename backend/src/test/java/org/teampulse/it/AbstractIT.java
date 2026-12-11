package org.teampulse.it;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.teampulse.common.TenantContext;
import org.teampulse.iam.IamRepository;
import org.teampulse.iam.Permission;
import org.teampulse.org.OrgRepository;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.MountableFile;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * Basis der Integrationstests: echte PostgreSQL-Instanz (Testcontainers), Migrationen wie produktiv,
 * OIDC-Token simuliert (Signaturprüfung des IdP wird durch Spring Security Test ersetzt).
 */
// Standard der Integrationstests: Entwicklungsumgebung mit Erstbindung über Benutzernamen (E-28).
// Die Modi SUBJECT und VERIFIED_EMAIL werden in eigenen Testklassen mit überschriebenen Eigenschaften geprüft.
@SpringBootTest(properties = {"teampulse.environment=development", "teampulse.security.binding-mode=USERNAME_DEV"})
@AutoConfigureMockMvc
@org.springframework.context.annotation.Import(AbstractIT.ClockConfig.class)
public abstract class AbstractIT {

    /** Steuerbare Uhr (N-4). Tests, die sie verstellen, setzen sie in @AfterEach zurück. */
    @org.springframework.boot.test.context.TestConfiguration
    static class ClockConfig {
        @org.springframework.context.annotation.Bean
        @org.springframework.context.annotation.Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    @Autowired
    protected TestClock clock;

    public static final String ISSUER = "http://test-issuer/realms/teampulse";

    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine")
            .withCopyFileToContainer(MountableFile.forClasspathResource("db-test-init.sql"),
                    "/docker-entrypoint-initdb.d/00-init.sql");

    static {
        POSTGRES.start();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry r) {
        r.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        r.add("spring.datasource.username", POSTGRES::getUsername);
        r.add("spring.datasource.password", POSTGRES::getPassword);
        r.add("spring.flyway.user", POSTGRES::getUsername);
        r.add("spring.flyway.password", POSTGRES::getPassword);
        r.add("teampulse.security.issuer", () -> ISSUER);
        r.add("teampulse.bootstrap.admin-username", () -> "");
    }

    @Autowired
    protected MockMvc mvc;
    @Autowired
    protected IamRepository iam;
    @Autowired
    protected OrgRepository org;
    @Autowired
    protected TenantContext tenant;
    @Autowired
    protected JdbcClient jdbc;
    @Autowired
    protected ObjectMapper json;

    protected static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    }

    protected LocalDate today() {
        return LocalDate.now(clock);
    }

    /** Simuliertes OIDC-Token für einen Benutzernamen. */
    protected RequestPostProcessor as(String username) {
        return jwt().jwt(j -> j.subject("sub-" + username).issuer(ISSUER).claim("preferred_username", username));
    }

    protected UUID createUser(String username) {
        UUID id = UUID.randomUUID();
        iam.insertUser(tenant.tenantId(), id, username, "Test " + username, null);
        return id;
    }

    protected UUID roleId(String key) {
        return iam.findRoleByKey(tenant.tenantId(), key).orElseThrow().id();
    }

    /** Zuweisung direkt in der DB (Testvorbereitung, ohne Regeln). */
    protected void grant(UUID userId, String roleKey, UUID unit, boolean inherit) {
        iam.insertAssignment(tenant.tenantId(), new IamRepository.AssignmentRow(UUID.randomUUID(), userId,
                roleId(roleKey), unit, unit != null && inherit, today(), null, null, "Test", null, null, null));
    }

    protected String newUserWith(String roleKey, UUID unit, boolean inherit) {
        String u = unique(roleKey.toLowerCase());
        grant(createUser(u), roleKey, unit, inherit);
        return u;
    }

    /** Wie die Bootstrap-Administration: Organisationsadministration, Revision und Benutzeradministration, mandantenweit. */
    protected String newAdmin() {
        String u = newUserWith("ORG_ADMIN", null, false);
        UUID id = iam.findUserByUsername(tenant.tenantId(), u).orElseThrow().id();
        grant(id, "AUDITOR", null, false);
        grant(id, "USER_ADMIN", null, false);
        return u;
    }

    /** Organisationsadministration OHNE Benutzeradministration (Trennung E-30a). */
    protected String newOrgAdminOnly() {
        return newUserWith("ORG_ADMIN", null, false);
    }

    /** Rolle mit frei gewählten Rechten (Testvorbereitung). */
    protected UUID customRole(Permission... perms) {
        String key = "R_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_');
        UUID id = UUID.randomUUID();
        iam.insertRole(tenant.tenantId(), id, key, "Testrolle " + key, null);
        iam.replaceRolePermissions(id, java.util.EnumSet.copyOf(java.util.List.of(perms)));
        return id;
    }

    /** Zuweisung einer Rolle (per ID) mit Gültigkeit direkt in der DB. */
    protected UUID grantRole(UUID user, UUID roleId, UUID unit, boolean inherit, LocalDate from, LocalDate to) {
        UUID id = UUID.randomUUID();
        iam.insertAssignment(tenant.tenantId(), new IamRepository.AssignmentRow(id, user, roleId, unit,
                unit != null && inherit, from, to, null, "Test", null, null, null));
        return id;
    }

    protected UUID userId(String username) {
        return iam.findUserByUsername(tenant.tenantId(), username).orElseThrow().id();
    }

    /** Rolle nur mit Leserecht auf die Struktur (für Vergabetests ohne Rechteausweitung). */
    protected UUID readerRole() {
        String key = "LESEN_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_');
        UUID id = UUID.randomUUID();
        iam.insertRole(tenant.tenantId(), id, key, "Nur lesen (Test)", null);
        iam.replaceRolePermissions(id, java.util.EnumSet.of(Permission.ORG_READ));
        return id;
    }

    protected UUID typeId(String admin) throws Exception {
        String key = "T_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_');
        JsonNode n = body(perform(post("/api/org/types"), admin,
                Map.of("key", key, "labelDe", "Testtyp", "maySurveyUnit", true, "sortOrder", 1, "active", true))
                .andReturnStatus(201));
        return UUID.fromString(n.get("id").asString());
    }

    protected UUID createUnit(String admin, UUID parent, UUID type, String name) throws Exception {
        var body = new java.util.HashMap<String, Object>();
        body.put("parentId", parent);
        body.put("typeId", type);
        body.put("name", name);
        JsonNode n = body(perform(post("/api/org/units"), admin, body).andReturnStatus(201));
        return UUID.fromString(n.get("id").asString());
    }

    // ---------- HTTP-Hilfen ----------

    protected Call perform(MockHttpServletRequestBuilder req, String user, Object body) throws Exception {
        if (user != null) {
            req.with(as(user));
        }
        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        return new Call(mvc.perform(req));
    }

    protected Call getAs(String user, String url) throws Exception {
        return perform(get(url), user, null);
    }

    protected Call postAs(String user, String url, Object body) throws Exception {
        return perform(post(url), user, body);
    }

    protected Call putAs(String user, String url, Object body) throws Exception {
        return perform(put(url), user, body);
    }

    protected JsonNode body(String s) {
        return json.readTree(s);
    }

    public record Call(ResultActions actions) {
        public int status() {
            return actions.andReturn().getResponse().getStatus();
        }

        public String content() throws Exception {
            return actions.andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        }

        public String andReturnStatus(int expected) throws Exception {
            int s = status();
            if (s != expected) {
                throw new AssertionError("Erwartet HTTP " + expected + ", erhalten " + s + ": " + content());
            }
            return content();
        }
    }
}
