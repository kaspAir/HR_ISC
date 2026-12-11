package org.teampulse.it;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.teampulse.common.InvariantLockRepository;
import org.teampulse.iam.Permission;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * N-1: Parallele Änderungen, die gemeinsam eine SoD-Invariante verletzen würden, dürfen nie beide erfolgreich sein –
 * Rollenzuweisungen untereinander, Rollendefinitionen, Strukturänderungen und Mandanteneinstellungen.
 * Jedes Szenario wird mehrfach mit gleichzeitigem Start ausgeführt.
 */
class ConcurrencyIT extends AbstractIT {

    static final int ROUNDS = 6;
    String adminA, adminB, structureAdmin;
    UUID type, root, vs1, vs2;

    @BeforeEach
    void setUp() throws Exception {
        structureAdmin = newAdmin();
        type = typeId(structureAdmin);
        root = createUnit(structureAdmin, null, type, "Wurzel");
        vs1 = createUnit(structureAdmin, root, type, "VS1");
        vs2 = createUnit(structureAdmin, root, type, "VS2");
        UUID all = customRole(Permission.values());
        adminA = unique("adm-a");
        adminB = unique("adm-b");
        grantRole(createUser(adminA), all, null, false, today(), null);
        grantRole(createUser(adminB), all, null, false, today(), null);
    }

    private int[] parallel(Callable<Integer> a, Callable<Integer> b) throws Exception {
        CountDownLatch go = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        var fa = pool.submit(() -> { go.await(); return a.call(); });
        var fb = pool.submit(() -> { go.await(); return b.call(); });
        go.countDown();
        int[] r = {fa.get(), fb.get()};
        pool.shutdown();
        return r;
    }

    private Map<String, Object> assignment(UUID user, String role, UUID unit, boolean inherit) {
        Map<String, Object> m = new HashMap<>();
        m.put("userId", user);
        m.put("roleId", roleId(role));
        m.put("orgUnitId", unit);
        m.put("includeDescendants", inherit);
        return m;
    }

    private static long successes(int[] r) {
        return java.util.Arrays.stream(r).filter(s -> s >= 200 && s < 300).count();
    }

    @Test
    void paralleleRollenzuweisungenDurchVerschiedeneAdministratoren() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            UUID t1 = createUnit(structureAdmin, vs1, type, "T" + i);
            UUID u = createUser(unique("u"));
            int[] r = parallel(
                    () -> postAs(adminA, "/api/iam/assignments", assignment(u, "TOKEN_DISTRIBUTION", vs1, true)).status(),
                    () -> postAs(adminB, "/api/iam/assignments", assignment(u, "TEAM_LEAD", t1, false)).status());
            assertThat(successes(r)).as("Runde " + i + ": " + r[0] + "/" + r[1]).isEqualTo(1);
            assertThat(r).contains(409);
            assertThat(iam.listAssignmentsOfUser(tenant.tenantId(), u)).hasSize(1);
        }
    }

    @Test
    void rollendefinitionUndZuweisungParallel() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            UUID t1 = createUnit(structureAdmin, vs1, type, "T" + i);
            UUID role = customRole(Permission.ORG_READ);
            UUID u = createUser(unique("u"));
            grantRole(u, role, t1, false, today(), null);
            int[] r = parallel(
                    () -> putAs(adminA, "/api/iam/roles/" + role,
                            Map.of("name", "Erweitert", "permissions", List.of("ORG_READ", "RESULT_READ"))).status(),
                    () -> postAs(adminB, "/api/iam/assignments", assignment(u, "TOKEN_DISTRIBUTION", vs1, true)).status());
            assertThat(successes(r)).as("Runde " + i + ": " + r[0] + "/" + r[1]).isEqualTo(1);
        }
    }

    @Test
    void strukturaenderungUndZuweisungParallel() throws Exception {
        for (int i = 0; i < ROUNDS; i++) {
            UUID t3 = createUnit(structureAdmin, vs2, type, "T3-" + i);
            UUID u = createUser(unique("u"));
            grantRole(u, roleId("TEAM_LEAD"), t3, false, today(), null);
            int[] r = parallel(
                    () -> postAs(adminA, "/api/org/units/" + t3 + "/move", Map.of("newParentId", vs1)).status(),
                    () -> postAs(adminB, "/api/iam/assignments", assignment(u, "TOKEN_DISTRIBUTION", vs1, true)).status());
            assertThat(successes(r)).as("Runde " + i + ": " + r[0] + "/" + r[1]).isEqualTo(1);
            assertThat(r).contains(409);
        }
    }

    @Test
    void mandanteinstellungWartetAufInvariantenSperre() throws Exception {
        try (Connection holder = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Connection other = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            holder.setAutoCommit(false);
            try (var ps = holder.prepareStatement("select pg_advisory_xact_lock(hashtext(?))")) {
                ps.setString(1, InvariantLockRepository.key(tenant.tenantId()));
                ps.execute();
            }
            try (var st = other.createStatement()) {
                st.execute("set statement_timeout = 1500");
                // Solange die Sperre gehalten wird, blockiert jede Änderung sicherheitsrelevanter Einstellungen
                assertThatThrownBy(() -> st.execute("update tenant_setting set value = value where key = 'sod.tokenIssueVsResult'"))
                        .isInstanceOf(SQLException.class).hasMessageContaining("statement timeout");
                holder.rollback();
                st.execute("update tenant_setting set value = value where key = 'sod.tokenIssueVsResult'");
            }
        }
    }
}
