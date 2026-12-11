package org.teampulse.iam;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.AccessDeniedProblem;
import org.teampulse.common.DomainException;
import org.teampulse.common.StructureSnapshot;
import org.teampulse.common.TeamPulseProperties;
import org.teampulse.common.TenantContext;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Benutzer-, Rollen- und Zuweisungsverwaltung mit den Regeln aus Dok. 02:
 * Geltungsbereich des Vergebenden, keine Selbstzuweisung, keine Rechteausweitung (SoD-3),
 * Unvereinbarkeiten SoD-1, SoD-2, SoD-5.
 */
@Service
public class IamService {

    public static final String SETTING_SOD5 = "sod.tokenIssueVsResult";
    private static final Pattern USERNAME = Pattern.compile("^[a-z0-9][a-z0-9._-]{1,62}$");
    private static final Pattern ROLE_KEY = Pattern.compile("^[A-Z0-9_]{2,40}$");

    private final IamRepository repo;
    private final AuthorizationService authz;
    private final AuditService audit;
    private final TenantContext tenant;
    private final TeamPulseProperties props;
    private final Clock clock;

    public IamService(IamRepository repo, AuthorizationService authz, AuditService audit, TenantContext tenant,
                      TeamPulseProperties props, Clock clock) {
        this.repo = repo;
        this.authz = authz;
        this.audit = audit;
        this.tenant = tenant;
        this.props = props;
        this.clock = clock;
    }

    private Actor actor() {
        CurrentUser u = authz.currentUser();
        return new Actor(u.id(), u.username());
    }

    public boolean sod5Active() {
        return !"false".equalsIgnoreCase(repo.setting(tenant.tenantId(), SETTING_SOD5).orElse("true"));
    }

    // ---------------- Benutzer ----------------
    //
    // Berechtigungsmodell für globale Konten (B-001, Dok. 02 §3a):
    // - Konten sind mandantenweit eindeutig; Rechte entstehen nur über bereichsbezogene Zuweisungen.
    // - SICHTBAR ist ein Konto für eine vergebende Person, wenn sie mandantenweites IAM_ASSIGN hat, wenn sie das
    //   Konto VERWALTET, oder wenn mindestens eine wirksame Zuweisung des Kontos in ihrem IAM_ASSIGN-Bereich liegt.
    // - VERWALTEN (Name, E-Mail, Status ändern; E-Mail einsehen) darf sie ein Konto nur, wenn sie mandantenweites
    //   IAM_ASSIGN hat oder ALLE wirksamen Zuweisungen des Kontos in ihrem Bereich liegen (bei vererbten Zuweisungen
    //   inkl. Teilbaum). Ein Konto ohne wirksame Zuweisung verwaltet nur, wer es erfasst hat (oder mandantenweit).
    // - Für bereichsbezogene Zuweisungen an bestehende Konten anderer Bereiche dient die Suche per exaktem
    //   Benutzernamen (keine Auflistung fremder Konten).

    public record UserView(IamRepository.UserRow row, boolean manageable) {
    }

    private record AccessContext(boolean tenantWide, List<Grant> myGrants, StructureSnapshot snapshot,
                                 Map<UUID, List<IamRepository.AssignmentRow>> assignmentsByUser, UUID me,
                                 LocalDate today) {
    }

    private AccessContext accessContext() {
        LocalDate today = authz.today();
        Map<UUID, List<IamRepository.AssignmentRow>> byUser = new HashMap<>();
        for (var a : repo.listAssignments(tenant.tenantId())) {
            boolean effective = a.revokedAt() == null && (a.validTo() == null || a.validTo().isAfter(today));
            if (effective) {
                byUser.computeIfAbsent(a.userId(), k -> new ArrayList<>()).add(a);
            }
        }
        return new AccessContext(authz.holdsTenantWide(Permission.IAM_ASSIGN), authz.currentGrants(),
                authz.todaySnapshot(), byUser, authz.currentUser().id(), today);
    }

    private boolean coversAssignment(AccessContext c, IamRepository.AssignmentRow a) {
        if (a.orgUnitId() == null) {
            return c.tenantWide();
        }
        return c.myGrants().stream().anyMatch(g -> g.validOn(c.today()) && g.permissions().contains(Permission.IAM_ASSIGN)
                && (a.includeDescendants() ? GrantEvaluator.coversSubtree(g, a.orgUnitId(), c.snapshot())
                : GrantEvaluator.covers(g, a.orgUnitId(), c.snapshot())));
    }

    private boolean manageable(AccessContext c, IamRepository.UserRow u) {
        if (c.tenantWide()) {
            return true;
        }
        var assignments = c.assignmentsByUser().getOrDefault(u.id(), List.of());
        if (assignments.isEmpty()) {
            return c.me().equals(u.createdBy());
        }
        return assignments.stream().allMatch(a -> coversAssignment(c, a));
    }

    private boolean visible(AccessContext c, IamRepository.UserRow u) {
        if (c.tenantWide() || manageable(c, u)) {
            return true;
        }
        return c.assignmentsByUser().getOrDefault(u.id(), List.of()).stream()
                .anyMatch(a -> a.orgUnitId() != null && authz.allowsIn(Permission.IAM_ASSIGN, a.orgUnitId(), c.snapshot()));
    }

    /** Konten im eigenen Verwaltungs- bzw. Zuweisungsbereich (B-001). */
    public List<UserView> listUsers() {
        authz.requireAnywhere(Permission.IAM_ASSIGN);
        AccessContext c = accessContext();
        return repo.listUsers(tenant.tenantId()).stream()
                .filter(u -> visible(c, u))
                .map(u -> new UserView(u, manageable(c, u)))
                .toList();
    }

    /** Suche per exaktem Benutzernamen, um bestehende Konten bereichsbezogen zuweisen zu können (B-001 Ziff. 4). */
    public UserView lookupUser(String username) {
        authz.requireAnywhere(Permission.IAM_ASSIGN);
        String u = username == null ? "" : username.trim().toLowerCase();
        var row = repo.findUserByUsername(tenant.tenantId(), u)
                .orElseThrow(() -> DomainException.notFound("Benutzer"));
        return new UserView(row, manageable(accessContext(), row));
    }

    @Transactional
    public UserView createUser(String username, String displayName, String email) {
        authz.requireAnywhere(Permission.IAM_ASSIGN);
        String u = username == null ? "" : username.trim().toLowerCase();
        if (!USERNAME.matcher(u).matches()) {
            throw DomainException.invalid("USERNAME_INVALID",
                    "Benutzername: 2–63 Zeichen, Kleinbuchstaben, Ziffern, Punkt, Bindestrich, Unterstrich.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw DomainException.invalid("DISPLAY_NAME_REQUIRED", "Anzeigename ist erforderlich.");
        }
        if (repo.findUserByUsername(tenant.tenantId(), u).isPresent()) {
            throw DomainException.conflict("USERNAME_TAKEN", "Benutzername ist bereits vergeben.");
        }
        UUID id = UUID.randomUUID();
        Instant deadline = linkDeadline();
        repo.insertUser(tenant.tenantId(), id, u, displayName.trim(), blankToNull(email), authz.currentUser().id(), deadline);
        audit.record(tenant.tenantId(), actor(), "USER_CREATED", "user_account", id,
                mapOf("username", u, "displayName", displayName.trim(), "linkExpiresAt", deadline.toString()));
        return new UserView(repo.findUser(tenant.tenantId(), id).orElseThrow(), true);
    }

    @Transactional
    public UserView updateUser(UUID id, String displayName, String email, String status) {
        authz.requireAnywhere(Permission.IAM_ASSIGN);
        var before = repo.findUser(tenant.tenantId(), id).orElse(null);
        AccessContext c = accessContext();
        if (before == null) {
            // Keine Existenzauskunft an eingeschränkte Personen
            if (!c.tenantWide()) throw new AccessDeniedProblem();
            throw DomainException.notFound("Benutzer");
        }
        if (!manageable(c, before)) {
            throw new AccessDeniedProblem();
        }
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw DomainException.invalid("STATUS_INVALID", "Status muss ACTIVE oder DISABLED sein.");
        }
        if (id.equals(c.me()) && "DISABLED".equals(status)) {
            throw DomainException.conflict("SELF_DISABLE", "Das eigene Konto kann nicht deaktiviert werden.");
        }
        String dn = displayName == null || displayName.isBlank() ? before.displayName() : displayName.trim();
        repo.updateUser(tenant.tenantId(), id, dn, blankToNull(email), status);
        String renewed = null;
        if (before.subject() == null && "ACTIVE".equals(status)) {
            // Erneute Freigabe eines noch nicht gebundenen Kontos setzt die Bindungsfrist neu (B-002).
            Instant deadline = linkDeadline();
            repo.renewLinkDeadline(tenant.tenantId(), id, deadline);
            renewed = deadline.toString();
        }
        audit.record(tenant.tenantId(), actor(), "USER_UPDATED", "user_account", id,
                mapOf("before", mapOf("displayName", before.displayName(), "email", before.email(), "status", before.status()),
                        "after", mapOf("displayName", dn, "email", blankToNull(email), "status", status),
                        "linkExpiresAt", renewed));
        return new UserView(repo.findUser(tenant.tenantId(), id).orElseThrow(), true);
    }

    private Instant linkDeadline() {
        return Instant.now(clock).plus(Duration.ofDays(props.security().linkValidityDaysOrDefault()));
    }

    // ---------------- Rollen ----------------

    public List<IamRepository.RoleRow> listRoles() {
        AuthorizationTracker.markChecked();
        if (!authz.holdsTenantWide(Permission.IAM_ROLE_EDIT)) {
            authz.requireAnywhere(Permission.IAM_ASSIGN);
        }
        return repo.listRoles(tenant.tenantId());
    }

    @Transactional
    public IamRepository.RoleRow createRole(String key, String name, String description, Set<Permission> permissions) {
        authz.requireTenantWide(Permission.IAM_ROLE_EDIT);
        String k = key == null ? "" : key.trim().toUpperCase();
        if (!ROLE_KEY.matcher(k).matches()) {
            throw DomainException.invalid("ROLE_KEY_INVALID", "Schlüssel: 2–40 Zeichen A–Z, 0–9, _.");
        }
        if (name == null || name.isBlank()) {
            throw DomainException.invalid("ROLE_NAME_REQUIRED", "Name ist erforderlich.");
        }
        if (repo.findRoleByKey(tenant.tenantId(), k).isPresent()) {
            throw DomainException.conflict("ROLE_KEY_TAKEN", "Rollenschlüssel ist bereits vergeben.");
        }
        UUID id = UUID.randomUUID();
        repo.insertRole(tenant.tenantId(), id, k, name.trim(), blankToNull(description));
        Set<Permission> perms = permissions == null ? EnumSet.noneOf(Permission.class) : EnumSet.copyOf(nonEmpty(permissions));
        repo.replaceRolePermissions(id, perms);
        audit.record(tenant.tenantId(), actor(), "ROLE_CREATED", "role", id,
                mapOf("key", k, "name", name.trim(), "permissions", new TreeSet<>(perms.stream().map(Enum::name).toList())));
        return repo.findRole(tenant.tenantId(), id).orElseThrow();
    }

    @Transactional
    public IamRepository.RoleRow updateRole(UUID id, String name, String description, Set<Permission> permissions) {
        authz.requireTenantWide(Permission.IAM_ROLE_EDIT);
        var before = repo.findRole(tenant.tenantId(), id).orElseThrow(() -> DomainException.notFound("Rolle"));
        LocalDate today = authz.today();
        // Keine Selbstausweitung: Eine selbst gehaltene Rolle darf nicht verändert werden.
        boolean holds = authz.currentGrants().stream()
                .anyMatch(g -> g.roleId().equals(id) && !g.expiredOn(today));
        if (holds) {
            throw DomainException.conflict("ROLE_SELF_EDIT", "Eine selbst gehaltene Rolle kann nicht geändert werden.");
        }
        Set<Permission> perms = permissions == null ? before.permissions() : EnumSet.copyOf(nonEmpty(permissions));
        String n = name == null || name.isBlank() ? before.name() : name.trim();
        repo.updateRole(tenant.tenantId(), id, n, blankToNull(description));
        repo.replaceRolePermissions(id, perms);
        // Unvereinbarkeiten aller Inhaberinnen und Inhaber erneut prüfen.
        StructureSnapshot s = authz.todaySnapshot();
        Map<UUID, List<String>> violations = new LinkedHashMap<>();
        for (UUID holder : holdersOf(id)) {
            var v = GrantEvaluator.sodViolations(repo.grantsOfUser(tenant.tenantId(), holder), s, sod5Active());
            if (!v.isEmpty()) {
                violations.put(holder, v.stream().map(GrantEvaluator.SodViolation::rule).toList());
            }
        }
        if (!violations.isEmpty()) {
            throw DomainException.conflict("SOD_VIOLATION",
                    "Die Änderung würde für " + violations.size() + " Benutzer Unvereinbarkeiten erzeugen: "
                            + violations.values().stream().flatMap(List::stream).distinct().toList());
        }
        audit.record(tenant.tenantId(), actor(), "ROLE_UPDATED", "role", id,
                mapOf("before", mapOf("name", before.name(), "permissions", sorted(before.permissions())),
                        "after", mapOf("name", n, "permissions", sorted(perms))));
        authz.invalidate();
        return repo.findRole(tenant.tenantId(), id).orElseThrow();
    }

    private List<UUID> holdersOf(UUID roleId) {
        return repo.listAssignments(tenant.tenantId()).stream()
                .filter(a -> a.roleId().equals(roleId) && a.revokedAt() == null)
                .map(IamRepository.AssignmentRow::userId).distinct().toList();
    }

    // ---------------- Zuweisungen ----------------

    /** Sichtbar sind Zuweisungen, deren Geltungsbereich vom eigenen IAM_ASSIGN-Bereich abgedeckt ist. */
    public List<IamRepository.AssignmentRow> listAssignments(UUID userId) {
        authz.requireAnywhere(Permission.IAM_ASSIGN);
        StructureSnapshot s = authz.todaySnapshot();
        var all = userId == null ? repo.listAssignments(tenant.tenantId())
                : repo.listAssignmentsOfUser(tenant.tenantId(), userId);
        return all.stream().filter(a -> authz.allowsIn(Permission.IAM_ASSIGN, a.orgUnitId(), s)).toList();
    }

    @Transactional
    public IamRepository.AssignmentRow assign(UUID userId, UUID roleId, UUID orgUnitId, boolean includeDescendants,
                                              LocalDate validFrom, LocalDate validTo, String note) {
        StructureSnapshot s = authz.todaySnapshot();
        LocalDate today = authz.today();
        // 1. Vergebende Person muss den Zielbereich mit IAM_ASSIGN abdecken (bei Vererbung inkl. Teilbaum).
        authz.require(Permission.IAM_ASSIGN, orgUnitId);
        CurrentUser me = authz.currentUser();
        List<Grant> myGrants = authz.currentGrants();
        if (includeDescendants && orgUnitId != null && myGrants.stream().noneMatch(g -> g.validOn(today)
                && g.permissions().contains(Permission.IAM_ASSIGN) && GrantEvaluator.coversSubtree(g, orgUnitId, s))) {
            throw new AccessDeniedProblem();
        }
        // 2. Keine Selbstzuweisung (SoD-3).
        if (me.id().equals(userId)) {
            throw DomainException.conflict("SELF_ASSIGNMENT", "Selbstzuweisungen sind nicht zulässig.");
        }
        var user = repo.findUser(tenant.tenantId(), userId).orElseThrow(() -> DomainException.notFound("Benutzer"));
        if (!"ACTIVE".equals(user.status())) {
            throw DomainException.conflict("USER_DISABLED", "Benutzer ist deaktiviert.");
        }
        var role = repo.findRole(tenant.tenantId(), roleId).orElseThrow(() -> DomainException.notFound("Rolle"));
        if (orgUnitId != null) {
            var node = s.get(orgUnitId);
            if (node == null || !node.active()) {
                throw DomainException.conflict("SCOPE_INVALID", "Geltungsbereich ist heute keine aktive Organisationseinheit.");
            }
        }
        // 3. Keine Rechteausweitung (SoD-3): Jedes Recht der Rolle muss die vergebende Person im Zielbereich besitzen.
        for (Permission p : role.permissions()) {
            boolean ok = myGrants.stream().anyMatch(g -> g.validOn(today) && g.permissions().contains(p)
                    && (includeDescendants && orgUnitId != null ? GrantEvaluator.coversSubtree(g, orgUnitId, s)
                    : GrantEvaluator.covers(g, orgUnitId, s)));
            if (!ok) {
                throw DomainException.conflict("PRIVILEGE_ESCALATION",
                        "Rolle enthält das Recht " + p + ", das Sie im gewählten Bereich nicht besitzen.");
            }
        }
        LocalDate from = validFrom == null ? today : validFrom;
        if (validTo != null && !validTo.isAfter(from)) {
            throw DomainException.invalid("VALIDITY_INVALID", "«Gültig bis» muss nach «Gültig ab» liegen.");
        }
        if (validTo != null && !validTo.isAfter(today)) {
            throw DomainException.invalid("VALIDITY_INVALID", "Die Zuweisung wäre bereits abgelaufen.");
        }
        var row = new IamRepository.AssignmentRow(UUID.randomUUID(), userId, roleId, orgUnitId,
                orgUnitId != null && includeDescendants, from, validTo, me.id(), blankToNull(note), null, null, null);
        // 4. Unvereinbarkeiten (SoD-1, SoD-2, SoD-5).
        List<Grant> resulting = new ArrayList<>(repo.grantsOfUser(tenant.tenantId(), userId));
        resulting.add(IamRepository.toGrant(row, role));
        var violations = GrantEvaluator.sodViolations(resulting, s, sod5Active());
        if (!violations.isEmpty()) {
            throw DomainException.conflict(violations.get(0).rule().replace('-', '_'), violations.get(0).message());
        }
        repo.insertAssignment(tenant.tenantId(), row);
        audit.record(tenant.tenantId(), actor(), "ROLE_ASSIGNED", "role_assignment", row.id(),
                mapOf("userId", userId.toString(), "username", user.username(), "role", role.key(),
                        "orgUnitId", orgUnitId == null ? null : orgUnitId.toString(),
                        "includeDescendants", row.includeDescendants(), "validFrom", from.toString(),
                        "validTo", validTo == null ? null : validTo.toString()));
        return repo.findAssignment(tenant.tenantId(), row.id()).orElseThrow();
    }

    @Transactional
    public void revoke(UUID assignmentId) {
        var a = repo.findAssignment(tenant.tenantId(), assignmentId).orElse(null);
        if (a == null) {
            // Gleiches Verhalten wie bei fehlender Berechtigung (keine Enumeration).
            authz.requireTenantWide(Permission.IAM_ASSIGN);
            throw DomainException.notFound("Zuweisung");
        }
        // Gleiche Abdeckung wie bei der Vergabe: vererbte Zuweisungen nur mit Recht auf dem ganzen Teilbaum (B-003).
        if (a.includeDescendants() && a.orgUnitId() != null) {
            authz.requireSubtree(Permission.IAM_ASSIGN, a.orgUnitId());
        } else {
            authz.require(Permission.IAM_ASSIGN, a.orgUnitId());
        }
        if (a.revokedAt() != null) {
            throw DomainException.conflict("ALREADY_REVOKED", "Zuweisung ist bereits widerrufen.");
        }
        repo.revokeAssignment(tenant.tenantId(), assignmentId, authz.currentUser().id());
        audit.record(tenant.tenantId(), actor(), "ROLE_REVOKED", "role_assignment", assignmentId,
                mapOf("userId", a.userId().toString(), "roleId", a.roleId().toString(),
                        "orgUnitId", a.orgUnitId() == null ? null : a.orgUnitId().toString()));
    }

    public record UserSod(UUID userId, String username, List<GrantEvaluator.SodViolation> violations) {
    }

    /** Aktuelle Unvereinbarkeiten über alle Benutzer – z. B. nach Strukturänderungen (Bericht). */
    public List<UserSod> sodReport() {
        authz.requireTenantWide(Permission.IAM_ASSIGN);
        StructureSnapshot s = authz.todaySnapshot();
        boolean sod5 = sod5Active();
        List<UserSod> result = new ArrayList<>();
        for (var u : repo.listUsers(tenant.tenantId())) {
            var v = GrantEvaluator.sodViolations(repo.grantsOfUser(tenant.tenantId(), u.id()), s, sod5);
            if (!v.isEmpty()) {
                result.add(new UserSod(u.id(), u.username(), v));
            }
        }
        return result;
    }

    // ---------------- Hilfen ----------------

    private static Set<Permission> nonEmpty(Set<Permission> p) {
        return p.isEmpty() ? EnumSet.noneOf(Permission.class) : p;
    }

    private static List<String> sorted(Set<Permission> p) {
        return p.stream().map(Enum::name).sorted().toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    static Map<String, Object> mapOf(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }
}
