package org.teampulse.iam;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.AccessDeniedProblem;
import org.teampulse.common.DomainException;
import org.teampulse.common.InvariantLockRepository;
import org.teampulse.common.TooManyRequestsProblem;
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
    private final InvariantLockRepository lock;
    private final SodGuard sod;
    private final LookupRateLimiter lookupLimiter;

    public IamService(IamRepository repo, AuthorizationService authz, AuditService audit, TenantContext tenant,
                      TeamPulseProperties props, Clock clock, InvariantLockRepository lock, SodGuard sod,
                      LookupRateLimiter lookupLimiter) {
        this.repo = repo;
        this.authz = authz;
        this.audit = audit;
        this.tenant = tenant;
        this.props = props;
        this.clock = clock;
        this.lock = lock;
        this.sod = sod;
        this.lookupLimiter = lookupLimiter;
    }

    /**
     * N-1: Erster Schritt jeder invariantenrelevanten Änderung – Sperre erwerben und die zwischengespeicherte Sicht
     * verwerfen, damit alle folgenden Prüfungen den nach der Sperre gültigen Zustand lesen.
     */
    private void lockInvariants() {
        lock.acquire(tenant.tenantId());
        authz.invalidate();
    }

    private Actor actor() {
        CurrentUser u = authz.currentUser();
        return new Actor(u.id(), u.username());
    }

    public boolean sod5Active() {
        return sod.sod5Active();
    }

    // ---------------- Benutzer ----------------
    //
    // Modell (ADR-0008 §1, E-30, E-30a):
    // - SEHEN: mandantenweites IAM_ASSIGN oder IAM_USER_ADMIN, oder mindestens eine wirksame Zuweisung im eigenen
    //   IAM_ASSIGN-Bereich, oder das Konto wird (für den Anzeigenamen) verwaltet.
    // - ANZEIGENAMEN ÄNDERN («manageable»): mandantenweites IAM_ASSIGN oder IAM_USER_ADMIN, oder alle wirksamen
    //   Zuweisungen im eigenen Bereich, oder selbst erfasst ohne Zuweisung.
    // - GLOBALE KONTOVERWALTUNG («administrable»): nur mandantenweites IAM_USER_ADMIN – Deaktivierung, Reaktivierung,
    //   E-Mail, Identitätszuordnung (issuer/sub) und Erneuerung der Bindungsfrist. Eine bestehende Bindung ist
    //   unveränderlich (Änderung nur über das Verfahren US-313).

    public record UserView(IamRepository.UserRow row, boolean manageable, boolean administrable) {
    }

    private record AccessContext(boolean tenantAssign, boolean userAdmin, List<Grant> myGrants, StructureSnapshot snapshot,
                                 Map<UUID, List<IamRepository.AssignmentRow>> assignmentsByUser, UUID me,
                                 LocalDate today) {
        boolean seesAll() {
            return tenantAssign || userAdmin;
        }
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
        return new AccessContext(authz.holdsTenantWide(Permission.IAM_ASSIGN),
                authz.holdsTenantWide(Permission.IAM_USER_ADMIN), authz.currentGrants(),
                authz.todaySnapshot(), byUser, authz.currentUser().id(), today);
    }

    private boolean coversAssignment(AccessContext c, IamRepository.AssignmentRow a) {
        if (a.orgUnitId() == null) {
            return c.tenantAssign();
        }
        return c.myGrants().stream().anyMatch(g -> g.validOn(c.today()) && g.permissions().contains(Permission.IAM_ASSIGN)
                && (a.includeDescendants() ? GrantEvaluator.coversSubtree(g, a.orgUnitId(), c.snapshot())
                : GrantEvaluator.covers(g, a.orgUnitId(), c.snapshot())));
    }

    private boolean manageable(AccessContext c, IamRepository.UserRow u) {
        if (c.seesAll()) {
            return true;
        }
        var assignments = c.assignmentsByUser().getOrDefault(u.id(), List.of());
        if (assignments.isEmpty()) {
            return c.me().equals(u.createdBy());
        }
        return assignments.stream().allMatch(a -> coversAssignment(c, a));
    }

    private boolean visible(AccessContext c, IamRepository.UserRow u) {
        if (c.seesAll() || manageable(c, u)) {
            return true;
        }
        return c.assignmentsByUser().getOrDefault(u.id(), List.of()).stream()
                .anyMatch(a -> a.orgUnitId() != null && authz.allowsIn(Permission.IAM_ASSIGN, a.orgUnitId(), c.snapshot()));
    }

    private void requireAssignOrUserAdmin() {
        AuthorizationTracker.markChecked();
        if (!authz.holdsTenantWide(Permission.IAM_USER_ADMIN)) {
            authz.requireAnywhere(Permission.IAM_ASSIGN);
        }
    }

    /** Konten im eigenen Verwaltungs- bzw. Zuweisungsbereich (B-001). */
    public List<UserView> listUsers() {
        requireAssignOrUserAdmin();
        AccessContext c = accessContext();
        return repo.listUsers(tenant.tenantId()).stream()
                .filter(u -> visible(c, u))
                .map(u -> new UserView(u, manageable(c, u), c.userAdmin()))
                .toList();
    }

    /** Minimalangaben der exakten Benutzersuche (N-7). */
    public record LookupResult(UUID id, String username, String displayName) {
    }

    /**
     * N-7: Suche ausschliesslich per exaktem Benutzernamen (keine Wildcards/Teilsuche; Eingaben ausserhalb des
     * Benutzernamenformats werden abgelehnt), begrenzt je Person und protokolliert mit minimalen Angaben.
     */
    @Transactional
    public java.util.Optional<LookupResult> lookupUser(String username) {
        requireAssignOrUserAdmin();
        String u = username == null ? "" : username.trim().toLowerCase();
        if (!USERNAME.matcher(u).matches()) {
            throw DomainException.invalid("LOOKUP_INVALID", "Nur ein vollständiger, exakter Benutzername ist zulässig.");
        }
        if (!lookupLimiter.tryAcquire(authz.currentUser().id())) {
            throw new TooManyRequestsProblem();
        }
        var row = repo.findUserByUsername(tenant.tenantId(), u);
        audit.record(tenant.tenantId(), actor(), "USER_LOOKUP", "user_account", row.map(r -> r.id()).orElse(null),
                mapOf("found", row.isPresent()));
        return row.map(r -> new LookupResult(r.id(), r.username(), r.displayName()));
    }

    @Transactional
    public UserView createUser(String username, String displayName, String email, String issuer, String subject) {
        lockInvariants();
        requireAssignOrUserAdmin();
        boolean userAdmin = authz.holdsTenantWide(Permission.IAM_USER_ADMIN);
        String u = username == null ? "" : username.trim().toLowerCase();
        if (!USERNAME.matcher(u).matches()) {
            throw DomainException.invalid("USERNAME_INVALID",
                    "Benutzername: 2–63 Zeichen, Kleinbuchstaben, Ziffern, Punkt, Bindestrich, Unterstrich.");
        }
        if (displayName == null || displayName.isBlank()) {
            throw DomainException.invalid("DISPLAY_NAME_REQUIRED", "Anzeigename ist erforderlich.");
        }
        String mail = blankToNull(email), iss = blankToNull(issuer), sub = blankToNull(subject);
        if ((mail != null || iss != null || sub != null) && !userAdmin) {
            // Bindungsrelevante Merkmale nur durch die mandantenweite Benutzeradministration (E-30)
            throw new AccessDeniedProblem();
        }
        if ((iss == null) != (sub == null)) {
            throw DomainException.invalid("IDENTITY_INCOMPLETE", "Aussteller und Subjekt nur gemeinsam angeben.");
        }
        if (repo.findUserByUsername(tenant.tenantId(), u).isPresent()) {
            throw DomainException.conflict("USERNAME_TAKEN", "Benutzername ist bereits vergeben.");
        }
        if (iss != null && repo.findUserBySubject(tenant.tenantId(), iss, sub).isPresent()) {
            throw DomainException.conflict("IDENTITY_TAKEN", "Diese Identität ist bereits einem Konto zugeordnet.");
        }
        UUID id = UUID.randomUUID();
        Instant deadline = iss == null ? linkDeadline() : null;
        repo.insertUserWithIdentity(tenant.tenantId(), id, u, displayName.trim(), mail, authz.currentUser().id(),
                deadline, iss, sub);
        audit.record(tenant.tenantId(), actor(), "USER_CREATED", "user_account", id,
                mapOf("username", u, "displayName", displayName.trim(), "identityAssigned", iss != null,
                        "emailSet", mail != null, "linkExpiresAt", deadline == null ? null : deadline.toString()));
        return new UserView(repo.findUser(tenant.tenantId(), id).orElseThrow(), true, userAdmin);
    }

    /**
     * Ändert ein Konto. {@code null} bedeutet «unverändert»; eine leere E-Mail entfernt sie.
     * Statuswechsel, E-Mail und Identitätszuordnung nur mit mandantenweitem IAM_USER_ADMIN (E-30, E-30a).
     */
    @Transactional
    public UserView updateUser(UUID id, String displayName, String email, String status, String issuer, String subject) {
        lockInvariants();
        requireAssignOrUserAdmin();
        var before = repo.findUser(tenant.tenantId(), id).orElse(null);
        AccessContext c = accessContext();
        if (before == null) {
            // Keine Existenzauskunft an eingeschränkte Personen
            if (!c.seesAll()) throw new AccessDeniedProblem();
            throw DomainException.notFound("Benutzer");
        }
        if (status != null && !"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw DomainException.invalid("STATUS_INVALID", "Status muss ACTIVE oder DISABLED sein.");
        }
        String newStatus = status == null ? before.status() : status;
        String newEmail = email == null ? before.email() : blankToNull(email);
        String iss = blankToNull(issuer), sub = blankToNull(subject);
        boolean statusChange = !newStatus.equals(before.status());
        boolean emailChange = !java.util.Objects.equals(newEmail, before.email());
        boolean identityChange = iss != null || sub != null;
        boolean nameChange = displayName != null && !displayName.isBlank() && !displayName.trim().equals(before.displayName());

        if ((statusChange || emailChange || identityChange) && !c.userAdmin()) {
            throw new AccessDeniedProblem();
        }
        if (nameChange && !manageable(c, before)) {
            throw new AccessDeniedProblem();
        }
        if (!statusChange && !emailChange && !identityChange && !nameChange && !c.userAdmin() && !manageable(c, before)) {
            throw new AccessDeniedProblem();
        }
        if (id.equals(c.me()) && "DISABLED".equals(newStatus) && statusChange) {
            throw DomainException.conflict("SELF_DISABLE", "Das eigene Konto kann nicht deaktiviert werden.");
        }
        if (identityChange) {
            if (before.subject() != null) {
                throw DomainException.conflict("BINDING_LOCKED",
                        "Eine bestehende Identitätsbindung kann nur über das kontrollierte Verfahren (US-313) geändert werden.");
            }
            if (iss == null || sub == null) {
                throw DomainException.invalid("IDENTITY_INCOMPLETE", "Aussteller und Subjekt nur gemeinsam angeben.");
            }
            if (repo.findUserBySubject(tenant.tenantId(), iss, sub).isPresent()) {
                throw DomainException.conflict("IDENTITY_TAKEN", "Diese Identität ist bereits einem Konto zugeordnet.");
            }
            repo.assignIdentity(tenant.tenantId(), id, iss, sub);
        }
        String dn = nameChange ? displayName.trim() : before.displayName();
        repo.updateUser(tenant.tenantId(), id, dn, newEmail, newStatus);
        String renewed = null;
        if (c.userAdmin() && before.subject() == null && !identityChange && "ACTIVE".equals(newStatus)) {
            // Erneute Freigabe eines noch nicht gebundenen Kontos setzt die Bindungsfrist neu (B-002) – nur durch
            // die Benutzeradministration, da bindungsrelevant.
            Instant deadline = linkDeadline();
            repo.renewLinkDeadline(tenant.tenantId(), id, deadline);
            renewed = deadline.toString();
        }
        audit.record(tenant.tenantId(), actor(), "USER_UPDATED", "user_account", id,
                mapOf("displayNameChanged", nameChange, "emailChanged", emailChange, "identityAssigned", identityChange,
                        "statusBefore", before.status(), "statusAfter", newStatus, "linkExpiresAt", renewed));
        return new UserView(repo.findUser(tenant.tenantId(), id).orElseThrow(), manageable(c, before), c.userAdmin());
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
        lockInvariants();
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
        lockInvariants();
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
        // Unvereinbarkeiten aller Inhaberinnen und Inhaber heute und an künftigen Stichtagen (N-1, N-3)
        var existing = sod.allViolations(today);
        repo.updateRole(tenant.tenantId(), id, n, blankToNull(description));
        repo.replaceRolePermissions(id, perms);
        sod.assertNoNewViolations(existing, today, authz, "SOD_VIOLATION",
                "Die Rollenänderung würde Unvereinbarkeiten erzeugen.");
        audit.record(tenant.tenantId(), actor(), "ROLE_UPDATED", "role", id,
                mapOf("before", mapOf("name", before.name(), "permissions", sorted(before.permissions())),
                        "after", mapOf("name", n, "permissions", sorted(perms))));
        authz.invalidate();
        return repo.findRole(tenant.tenantId(), id).orElseThrow();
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
        // N-1: Sperre zuerst – alle folgenden Prüfungen lesen den Zustand nach der Sperre.
        lockInvariants();
        StructureSnapshot s = authz.todaySnapshot();
        LocalDate today = authz.today();
        boolean subtree = includeDescendants && orgUnitId != null;
        // 1. Vergebende Person muss den Zielbereich heute mit IAM_ASSIGN abdecken (bei Vererbung inkl. Teilbaum).
        authz.require(Permission.IAM_ASSIGN, orgUnitId);
        CurrentUser me = authz.currentUser();
        List<Grant> myGrants = authz.currentGrants();
        if (subtree && myGrants.stream().noneMatch(g -> g.validOn(today)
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
        // 3. Keine Rechteausweitung (SoD-3): Jedes Recht der Rolle muss die vergebende Person heute besitzen.
        for (Permission p : role.permissions()) {
            boolean ok = myGrants.stream().anyMatch(g -> g.validOn(today) && g.permissions().contains(p)
                    && (subtree ? GrantEvaluator.coversSubtree(g, orgUnitId, s) : GrantEvaluator.covers(g, orgUnitId, s)));
            if (!ok) {
                throw DomainException.conflict("PRIVILEGE_ESCALATION",
                        "Rolle enthält das Recht " + p + ", das Sie im gewählten Bereich nicht besitzen.");
            }
        }
        LocalDate from = validFrom == null ? today : validFrom;
        if (from.isBefore(today)) {
            throw DomainException.invalid("VALIDITY_INVALID", "«Gültig ab» darf nicht in der Vergangenheit liegen.");
        }
        if (validTo != null && !validTo.isAfter(from)) {
            throw DomainException.invalid("VALIDITY_INVALID", "«Gültig bis» muss nach «Gültig ab» liegen.");
        }
        // 4. N-2: Die ganze Gültigkeit [from, validTo) muss lückenlos durch eigene gültige Zuweisungen gedeckt sein –
        //    für IAM_ASSIGN und für jedes weitergegebene Recht, auch über künftige Strukturänderungen hinweg.
        var snaps = sod.snapshots();
        var changes = sod.structureChangesFrom(from);
        var dates = GrantEvaluator.relevantDates(from, validTo, myGrants, changes);
        Set<Permission> needed = EnumSet.of(Permission.IAM_ASSIGN);
        needed.addAll(role.permissions());
        for (Permission p : needed) {
            LocalDate gap = GrantEvaluator.firstUncoveredDate(myGrants, p, orgUnitId, subtree, dates, snaps);
            if (gap != null) {
                throw DomainException.conflict("VALIDITY_EXCEEDS_GRANTOR",
                        "Die Zuweisung reicht über Ihre eigene Berechtigung hinaus: Ab " + gap + " besitzen Sie das Recht "
                                + p + " im gewählten Bereich nicht. Wählen Sie «Gültig bis» entsprechend.");
            }
        }
        var row = new IamRepository.AssignmentRow(UUID.randomUUID(), userId, roleId, orgUnitId, subtree, from, validTo,
                me.id(), blankToNull(note), null, null, null);
        // 5. Unvereinbarkeiten (SoD-1, -2, -5) heute und an allen künftigen Stichtagen (N-3).
        List<Grant> resulting = new ArrayList<>(repo.grantsOfUser(tenant.tenantId(), userId));
        resulting.add(IamRepository.toGrant(row, role));
        var violations = sod.violationsOverTime(userId, resulting, today, snaps, sod.structureChangesFrom(today), sod5Active());
        if (!violations.isEmpty()) {
            var v = violations.get(0);
            String when = v.firstDate().isAfter(today) ? " (ab " + v.firstDate() + " aufgrund geplanter Änderungen)" : "";
            throw DomainException.conflict(v.rule().replace('-', '_'), v.message() + when,
                    mapOf("rule", v.rule(), "firstDate", v.firstDate().toString()));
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
        lockInvariants();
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

    public record UserSod(UUID userId, String username, List<SodGuard.TimedViolation> violations) {
    }

    /** Bestehende und bereits absehbare künftige Unvereinbarkeiten über alle Konten (Bericht). */
    public List<UserSod> sodReport() {
        authz.requireTenantWide(Permission.IAM_ASSIGN);
        Map<UUID, List<SodGuard.TimedViolation>> byUser = new LinkedHashMap<>();
        for (var v : sod.allViolations(authz.today()).values()) {
            byUser.computeIfAbsent(v.userId(), k -> new ArrayList<>()).add(v);
        }
        List<UserSod> result = new ArrayList<>();
        byUser.forEach((uid, list) -> result.add(new UserSod(uid,
                repo.findUser(tenant.tenantId(), uid).map(IamRepository.UserRow::username).orElse("?"), list)));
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
