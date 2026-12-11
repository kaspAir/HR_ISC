package org.teampulse.iam;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Datenzugriff für Benutzer, Rollen und Zuweisungen. Jede Abfrage ist auf den Mandanten beschränkt. */
@Repository
public class IamRepository {

    private final JdbcClient jdbc;

    public IamRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ---------- Benutzer ----------

    public record UserRow(UUID id, String username, String displayName, String email, String issuer,
                          String subject, String status, Instant createdAt, Instant linkedAt, UUID createdBy,
                          Instant linkExpiresAt) {
    }

    private static UserRow mapUser(ResultSet rs, int i) throws SQLException {
        return new UserRow(rs.getObject("id", UUID.class), rs.getString("username"), rs.getString("display_name"),
                rs.getString("email"), rs.getString("issuer"), rs.getString("subject"), rs.getString("status"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("linked_at") == null ? null : rs.getTimestamp("linked_at").toInstant(),
                rs.getObject("created_by", UUID.class),
                rs.getTimestamp("link_expires_at") == null ? null : rs.getTimestamp("link_expires_at").toInstant());
    }

    public Optional<UserRow> findUserBySubject(UUID tenant, String issuer, String subject) {
        return jdbc.sql("select * from user_account where tenant_id = :t and issuer = :i and subject = :s")
                .param("t", tenant).param("i", issuer).param("s", subject).query(IamRepository::mapUser).optional();
    }

    public Optional<UserRow> findUserByUsername(UUID tenant, String username) {
        return jdbc.sql("select * from user_account where tenant_id = :t and username = :u")
                .param("t", tenant).param("u", username).query(IamRepository::mapUser).optional();
    }

    public Optional<UserRow> findUser(UUID tenant, UUID id) {
        return jdbc.sql("select * from user_account where tenant_id = :t and id = :id")
                .param("t", tenant).param("id", id).query(IamRepository::mapUser).optional();
    }

    public List<UserRow> listUsers(UUID tenant) {
        return jdbc.sql("select * from user_account where tenant_id = :t order by display_name, username")
                .param("t", tenant).query(IamRepository::mapUser).list();
    }

    public void insertUser(UUID tenant, UUID id, String username, String displayName, String email) {
        insertUser(tenant, id, username, displayName, email, null, null);
    }

    public void insertUser(UUID tenant, UUID id, String username, String displayName, String email, UUID createdBy,
                           Instant linkExpiresAt) {
        jdbc.sql("""
                insert into user_account (id, tenant_id, username, display_name, email, status, created_by, link_expires_at)
                values (:id, :t, :u, :d, :e, 'ACTIVE', :cb, :exp)
                """).param("id", id).param("t", tenant).param("u", username).param("d", displayName)
                .param("e", email).param("cb", createdBy)
                .param("exp", linkExpiresAt == null ? null : java.sql.Timestamp.from(linkExpiresAt)).update();
    }

    /** Konto mit vorab zugeordneter Identität (Bindungsmodus SUBJECT, E-28). */
    public void insertUserWithIdentity(UUID tenant, UUID id, String username, String displayName, String email,
                                       UUID createdBy, Instant linkExpiresAt, String issuer, String subject) {
        insertUser(tenant, id, username, displayName, email, createdBy, linkExpiresAt);
        if (issuer != null && subject != null) {
            assignIdentity(tenant, id, issuer, subject);
        }
    }

    /** Ordnet einem NOCH NICHT gebundenen Konto (issuer, sub) zu; bestehende Bindungen bleiben unveränderlich (US-313). */
    public int assignIdentity(UUID tenant, UUID id, String issuer, String subject) {
        return jdbc.sql("""
                update user_account set issuer = :i, subject = :s, linked_at = null
                where tenant_id = :t and id = :id and subject is null
                """).param("i", issuer).param("s", subject).param("t", tenant).param("id", id).update();
    }

    /** Erneuert die Bindungsfrist eines noch nicht gebundenen Kontos (B-002). */
    public void renewLinkDeadline(UUID tenant, UUID id, Instant linkExpiresAt) {
        jdbc.sql("update user_account set link_expires_at = :exp where tenant_id = :t and id = :id and subject is null")
                .param("exp", java.sql.Timestamp.from(linkExpiresAt)).param("t", tenant).param("id", id).update();
    }

    public void updateUser(UUID tenant, UUID id, String displayName, String email, String status) {
        jdbc.sql("update user_account set display_name = :d, email = :e, status = :s where tenant_id = :t and id = :id")
                .param("d", displayName).param("e", email).param("s", status).param("t", tenant).param("id", id)
                .update();
    }

    /** Bindet ein vorab erfasstes Konto beim ersten Login an (issuer, sub); danach unveränderlich. */
    public int linkUser(UUID tenant, UUID id, String issuer, String subject) {
        return jdbc.sql("""
                update user_account set issuer = :i, subject = :s, linked_at = now()
                where tenant_id = :t and id = :id and subject is null and status = 'ACTIVE'
                  and (link_expires_at is null or link_expires_at > now())
                """).param("i", issuer).param("s", subject).param("t", tenant).param("id", id).update();
    }

    // ---------- Rollen ----------

    public record RoleRow(UUID id, String key, String name, String description, boolean template,
                          Set<Permission> permissions) {
    }

    public List<RoleRow> listRoles(UUID tenant) {
        Map<UUID, Set<Permission>> perms = new HashMap<>();
        jdbc.sql("""
                select rp.role_id, rp.permission from role_permission rp join role r on r.id = rp.role_id
                where r.tenant_id = :t
                """).param("t", tenant).query(rs -> {
            perms.computeIfAbsent(rs.getObject("role_id", UUID.class), k -> EnumSet.noneOf(Permission.class))
                    .add(Permission.valueOf(rs.getString("permission")));
        });
        return jdbc.sql("select * from role where tenant_id = :t order by name").param("t", tenant)
                .query((rs, i) -> {
                    UUID id = rs.getObject("id", UUID.class);
                    return new RoleRow(id, rs.getString("key"), rs.getString("name"), rs.getString("description"),
                            rs.getBoolean("is_template"), perms.getOrDefault(id, EnumSet.noneOf(Permission.class)));
                }).list();
    }

    public Optional<RoleRow> findRole(UUID tenant, UUID id) {
        return listRoles(tenant).stream().filter(r -> r.id().equals(id)).findFirst();
    }

    public Optional<RoleRow> findRoleByKey(UUID tenant, String key) {
        return listRoles(tenant).stream().filter(r -> r.key().equals(key)).findFirst();
    }

    public void insertRole(UUID tenant, UUID id, String key, String name, String description) {
        jdbc.sql("insert into role (id, tenant_id, key, name, description) values (:id, :t, :k, :n, :d)")
                .param("id", id).param("t", tenant).param("k", key).param("n", name).param("d", description).update();
    }

    public void updateRole(UUID tenant, UUID id, String name, String description) {
        jdbc.sql("update role set name = :n, description = :d where tenant_id = :t and id = :id")
                .param("n", name).param("d", description).param("t", tenant).param("id", id).update();
    }

    public void replaceRolePermissions(UUID roleId, Set<Permission> permissions) {
        jdbc.sql("delete from role_permission where role_id = :r").param("r", roleId).update();
        for (Permission p : permissions) {
            jdbc.sql("insert into role_permission (role_id, permission) values (:r, :p)")
                    .param("r", roleId).param("p", p.name()).update();
        }
    }

    // ---------- Zuweisungen ----------

    public record AssignmentRow(UUID id, UUID userId, UUID roleId, UUID orgUnitId, boolean includeDescendants,
                                LocalDate validFrom, LocalDate validTo, UUID grantedBy, String note,
                                Instant createdAt, Instant revokedAt, UUID revokedBy) {
    }

    private static AssignmentRow mapAssignment(ResultSet rs, int i) throws SQLException {
        return new AssignmentRow(rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                rs.getObject("role_id", UUID.class), rs.getObject("org_unit_id", UUID.class),
                rs.getBoolean("include_descendants"), rs.getObject("valid_from", LocalDate.class),
                rs.getObject("valid_to", LocalDate.class), rs.getObject("granted_by", UUID.class),
                rs.getString("note"), rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("revoked_at") == null ? null : rs.getTimestamp("revoked_at").toInstant(),
                rs.getObject("revoked_by", UUID.class));
    }

    public List<AssignmentRow> listAssignments(UUID tenant) {
        return jdbc.sql("select * from role_assignment where tenant_id = :t order by created_at")
                .param("t", tenant).query(IamRepository::mapAssignment).list();
    }

    public List<AssignmentRow> listAssignmentsOfUser(UUID tenant, UUID userId) {
        return jdbc.sql("select * from role_assignment where tenant_id = :t and user_id = :u order by created_at")
                .param("t", tenant).param("u", userId).query(IamRepository::mapAssignment).list();
    }

    public Optional<AssignmentRow> findAssignment(UUID tenant, UUID id) {
        return jdbc.sql("select * from role_assignment where tenant_id = :t and id = :id")
                .param("t", tenant).param("id", id).query(IamRepository::mapAssignment).optional();
    }

    public void insertAssignment(UUID tenant, AssignmentRow a) {
        jdbc.sql("""
                insert into role_assignment (id, tenant_id, user_id, role_id, org_unit_id, include_descendants,
                                             valid_from, valid_to, granted_by, note)
                values (:id, :t, :u, :r, :o, :inh, :vf, :vt, :gb, :note)
                """).param("id", a.id()).param("t", tenant).param("u", a.userId()).param("r", a.roleId())
                .param("o", a.orgUnitId()).param("inh", a.includeDescendants()).param("vf", a.validFrom())
                .param("vt", a.validTo()).param("gb", a.grantedBy()).param("note", a.note()).update();
    }

    public void revokeAssignment(UUID tenant, UUID id, UUID by) {
        jdbc.sql("""
                update role_assignment set revoked_at = now(), revoked_by = :b
                where tenant_id = :t and id = :id and revoked_at is null
                """).param("b", by).param("t", tenant).param("id", id).update();
    }

    /** Nicht widerrufene Zuweisungen eines Benutzers als Grants (inkl. künftiger und abgelaufener). */
    public List<Grant> grantsOfUser(UUID tenant, UUID userId) {
        Map<UUID, RoleRow> roles = new HashMap<>();
        listRoles(tenant).forEach(r -> roles.put(r.id(), r));
        return listAssignmentsOfUser(tenant, userId).stream()
                .filter(a -> a.revokedAt() == null)
                .map(a -> toGrant(a, roles.get(a.roleId())))
                .toList();
    }

    public static Grant toGrant(AssignmentRow a, RoleRow role) {
        return new Grant(a.id(), a.roleId(), role.key(), role.permissions(), a.orgUnitId(),
                a.includeDescendants(), a.validFrom(), a.validTo());
    }

    public Optional<String> setting(UUID tenant, String key) {
        return jdbc.sql("select value from tenant_setting where tenant_id = :t and key = :k")
                .param("t", tenant).param("k", key).query(String.class).optional();
    }
}
