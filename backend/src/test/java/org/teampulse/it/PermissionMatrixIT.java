package org.teampulse.it;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.teampulse.iam.Permission;
import org.teampulse.questionnaire.QnrModel;
import org.teampulse.questionnaire.QuestionnaireRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * TS-IAM-1: Generierter Berechtigungsmatrix-Test. Für jede Rollenvorlage × Geltungsbereich × Ziel ×
 * Endpunkt wird das erwartete Ergebnis aus einem unabhängigen Orakel (eigene Elternkarte, eigene
 * Abdeckungslogik) berechnet und mit der echten API verglichen. Erwartet: 100 % Übereinstimmung.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PermissionMatrixIT extends AbstractIT {

    // Testorganisation: ROOT → VS1 → {T1, T2}; ROOT → VS2 → {T3}
    UUID root, vs1, vs2, t1, t2, t3, type, emailTarget, coreCategory, rootCategory;

    @Autowired
    QuestionnaireRepository qnrRepo;
    final Map<UUID, UUID> parentOf = new HashMap<>();
    final Map<UUID, String> names = new HashMap<>();

    record Scope(String label, UUID unit, boolean inherit) {
    }

    record Endpoint(String label, Permission permission, boolean tenantWide, boolean unitTarget) {
    }

    final List<Endpoint> endpoints = List.of(
            new Endpoint("GET history", Permission.ORG_READ, false, true),
            new Endpoint("PUT unit", Permission.ORG_EDIT, false, true),
            new Endpoint("POST child", Permission.ORG_EDIT, false, true),
            new Endpoint("GET types", Permission.ORG_READ, false, false),
            new Endpoint("POST type", Permission.ORG_EDIT, true, false),
            new Endpoint("GET audit head", Permission.AUDIT_READ, true, false),
            new Endpoint("GET users", Permission.IAM_ASSIGN, false, false),
            new Endpoint("PUT user email", Permission.IAM_USER_ADMIN, true, false),
            new Endpoint("POST core question", Permission.QNR_EDIT_CORE, true, false),
            new Endpoint("POST supplement question", Permission.QNR_EDIT_SUPPLEMENT, false, true),
            new Endpoint("GET sod-report", Permission.IAM_ASSIGN, true, false));

    @BeforeAll
    void structure() throws Exception {
        String admin = newAdmin();
        type = typeId(admin);
        root = createUnit(admin, null, type, "Matrix-Wurzel");
        emailTarget = createUser(unique("matrix-ziel"));
        coreCategory = UUID.randomUUID();
        rootCategory = UUID.randomUUID();
        var labels = new QnrModel.Labels("Matrix", null, null, null);
        qnrRepo.insertCategory(tenant.tenantId(), new QnrModel.Category(coreCategory, null,
                "M_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_'), labels, 0,
                QnrModel.Status.ACTIVE), null);
        vs1 = createUnit(admin, root, type, "Matrix-VS1");
        vs2 = createUnit(admin, root, type, "Matrix-VS2");
        t1 = createUnit(admin, vs1, type, "Matrix-T1");
        t2 = createUnit(admin, vs1, type, "Matrix-T2");
        t3 = createUnit(admin, vs2, type, "Matrix-T3");
        qnrRepo.insertCategory(tenant.tenantId(), new QnrModel.Category(rootCategory, root,
                "M_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_'),
                new QnrModel.Labels("Matrix Wurzel", null, null, null), 0,
                QnrModel.Status.ACTIVE), null);
        parentOf.put(vs1, root);
        parentOf.put(vs2, root);
        parentOf.put(t1, vs1);
        parentOf.put(t2, vs1);
        parentOf.put(t3, vs2);
        names.putAll(Map.of(root, "Matrix-Wurzel", vs1, "Matrix-VS1", vs2, "Matrix-VS2", t1, "Matrix-T1",
                t2, "Matrix-T2", t3, "Matrix-T3"));
    }

    /** Unabhängiges Orakel (bewusst ohne Produktionscode). */
    private boolean oracleCovers(Scope s, UUID target) {
        if (s.unit() == null) return true;
        if (target == null) return false;
        if (s.unit().equals(target)) return true;
        if (!s.inherit()) return false;
        UUID cur = parentOf.get(target);
        while (cur != null) {
            if (cur.equals(s.unit())) return true;
            cur = parentOf.get(cur);
        }
        return false;
    }

    private boolean expected(Set<Permission> perms, Scope s, Endpoint e, UUID target) {
        // Benutzerliste: IAM_ASSIGN irgendwo ODER mandantenweite Benutzeradministration (E-30a)
        if (e.label().equals("GET users")) {
            return perms.contains(Permission.IAM_ASSIGN) || (perms.contains(Permission.IAM_USER_ADMIN) && s.unit() == null);
        }
        if (!perms.contains(e.permission())) return false;
        if (e.tenantWide()) return s.unit() == null;
        if (!e.unitTarget()) return true; // «irgendwo» genügt
        return oracleCovers(s, target);
    }

    private int call(String user, Endpoint e, UUID target) throws Exception {
        return switch (e.label()) {
            case "GET history" -> getAs(user, "/api/org/units/" + target + "/history").status();
            case "PUT unit" -> putAs(user, "/api/org/units/" + target,
                    Map.of("typeId", type, "name", names.get(target))).status();
            case "POST child" -> postAs(user, "/api/org/units",
                    Map.of("parentId", target, "typeId", type, "name", unique("Kind"))).status();
            case "GET types" -> getAs(user, "/api/org/types").status();
            case "POST type" -> postAs(user, "/api/org/types", Map.of("key",
                    "M_" + UUID.randomUUID().toString().substring(0, 6).toUpperCase().replace('-', '_'),
                    "labelDe", "Matrix", "maySurveyUnit", false, "sortOrder", 0, "active", true)).status();
            case "GET audit head" -> getAs(user, "/api/audit/head").status();
            case "GET users" -> getAs(user, "/api/iam/users").status();
            case "POST core question" -> postAs(user, "/api/qnr/questions", Map.of("owner", "core",
                    "key", "M." + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                    "content", Map.of("text", Map.of("de", "Matrixfrage"), "categoryId", coreCategory, "polarity", "POSITIVE"))).status();
            case "POST supplement question" -> postAs(user, "/api/qnr/questions", Map.of("owner", target.toString(),
                    "key", "M." + UUID.randomUUID().toString().substring(0, 8).toUpperCase(),
                    "content", Map.of("text", Map.of("de", "Matrixfrage"), "categoryId", rootCategory, "polarity", "POSITIVE"))).status();
            case "PUT user email" -> putAs(user, "/api/iam/users/" + emailTarget,
                    Map.of("email", unique("m") + "@teampulse.invalid")).status();
            case "GET sod-report" -> getAs(user, "/api/iam/sod-report").status();
            default -> throw new IllegalStateException();
        };
    }

    @Test
    void matrixStimmtMitOrakelUeberein() throws Exception {
        List<Scope> scopes = List.of(new Scope("Mandant", null, false), new Scope("VS1 vererbt", vs1, true),
                new Scope("VS1 nicht vererbt", vs1, false), new Scope("T1", t1, false));
        List<UUID> targets = List.of(vs1, t1, t3);
        List<String> mismatches = new ArrayList<>();
        int checks = 0;
        for (var role : iam.listRoles(tenant.tenantId())) {
            if (!role.template()) continue;
            for (Scope s : scopes) {
                String user = newUserWith(role.key(), s.unit(), s.inherit());
                for (Endpoint e : endpoints) {
                    for (UUID target : e.unitTarget() ? targets : java.util.Collections.singletonList((UUID) null)) {
                        boolean exp = expected(role.permissions(), s, e, target);
                        int status = call(user, e, target);
                        boolean ok = status >= 200 && status < 300;
                        boolean denied = status == 403;
                        checks++;
                        if (exp != ok || (!exp && !denied)) {
                            mismatches.add(role.key() + " / " + s.label() + " / " + e.label() + " / "
                                    + names.getOrDefault(target, "-") + ": erwartet " + (exp ? "erlaubt" : "403")
                                    + ", erhalten " + status);
                        }
                    }
                }
            }
        }
        System.out.println("Berechtigungsmatrix: " + checks + " Prüfungen, " + mismatches.size() + " Abweichungen");
        assertThat(mismatches).isEmpty();
        assertThat(checks).isGreaterThan(400);
    }

    @Test
    void ohneAnmeldungImmer401() throws Exception {
        for (String url : List.of("/api/me", "/api/org/units", "/api/org/types", "/api/iam/users", "/api/iam/roles",
                "/api/iam/assignments", "/api/audit/events", "/api/org/units/" + t1 + "/history")) {
            assertThat(getAs(null, url).status()).as(url).isEqualTo(401);
        }
        assertThat(postAs(null, "/api/org/units", Map.of("name", "x")).status()).isEqualTo(401);
    }
}
