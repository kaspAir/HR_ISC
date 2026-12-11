package org.teampulse.iam;

import org.springframework.stereotype.Component;
import org.teampulse.common.DomainException;
import org.teampulse.common.StructureSnapshot;
import org.teampulse.common.StructureSnapshotProvider;
import org.teampulse.common.TenantContext;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;

/**
 * SoD-Invarianten über heutige UND bereits geplante künftige Stichtage (N-3).
 * Wird innerhalb der Transaktion nach Erwerb der Invarianten-Sperre (N-1) aufgerufen, sodass Prüfung und
 * Änderung konsistent sind. Liest den Zustand der laufenden Transaktion (inkl. noch nicht festgeschriebener Änderung).
 */
@Component
public class SodGuard {

    /** Ein Verstoss für ein Konto und eine Regel, mit erstem betroffenem Stichtag. */
    public record TimedViolation(UUID userId, String rule, LocalDate firstDate, String message) {
        String key() {
            return userId + "|" + rule;
        }
    }

    private final IamRepository repo;
    private final StructureSnapshotProvider structure;
    private final TenantContext tenant;

    public SodGuard(IamRepository repo, StructureSnapshotProvider structure, TenantContext tenant) {
        this.repo = repo;
        this.structure = structure;
        this.tenant = tenant;
    }

    public boolean sod5Active() {
        return !"false".equalsIgnoreCase(repo.setting(tenant.tenantId(), IamService.SETTING_SOD5).orElse("true"));
    }

    /** Schnappschüsse je Stichtag innerhalb einer Prüfung zwischenspeichern. */
    public Function<LocalDate, StructureSnapshot> snapshots() {
        Map<LocalDate, StructureSnapshot> cache = new HashMap<>();
        return d -> cache.computeIfAbsent(d, x -> structure.snapshot(tenant.tenantId(), x));
    }

    public List<LocalDate> structureChangesFrom(LocalDate from) {
        return structure.changeDatesFrom(tenant.tenantId(), from);
    }

    /** Verstösse eines Kontos ab {@code from} über alle relevanten Stichtage. */
    public List<TimedViolation> violationsOverTime(UUID userId, List<Grant> grants, LocalDate from,
                                                   Function<LocalDate, StructureSnapshot> snaps, List<LocalDate> changes,
                                                   boolean sod5) {
        Map<String, TimedViolation> first = new LinkedHashMap<>();
        for (LocalDate d : GrantEvaluator.relevantDates(from, null, grants, changes)) {
            for (var v : GrantEvaluator.sodViolations(grants, snaps.apply(d), sod5)) {
                first.putIfAbsent(v.rule(), new TimedViolation(userId, v.rule(), d, v.message()));
            }
        }
        return new ArrayList<>(first.values());
    }

    /** Alle Verstösse aller Konten ab {@code from} (für Vorher/Nachher-Vergleich und Bericht). */
    public Map<String, TimedViolation> allViolations(LocalDate from) {
        var snaps = snapshots();
        var changes = structureChangesFrom(from);
        boolean sod5 = sod5Active();
        Map<String, TimedViolation> result = new TreeMap<>();
        Map<UUID, List<Grant>> byUser = grantsByUser();
        for (var e : byUser.entrySet()) {
            for (var v : violationsOverTime(e.getKey(), e.getValue(), from, snaps, changes, sod5)) {
                result.put(v.key(), v);
            }
        }
        return result;
    }

    private Map<UUID, List<Grant>> grantsByUser() {
        Map<UUID, IamRepository.RoleRow> roles = new HashMap<>();
        repo.listRoles(tenant.tenantId()).forEach(r -> roles.put(r.id(), r));
        Map<UUID, List<Grant>> byUser = new HashMap<>();
        for (var a : repo.listAssignments(tenant.tenantId())) {
            if (a.revokedAt() == null) {
                byUser.computeIfAbsent(a.userId(), k -> new ArrayList<>())
                        .add(IamRepository.toGrant(a, roles.get(a.roleId())));
            }
        }
        return byUser;
    }

    /**
     * E-30b: Lehnt eine Änderung ab, wenn sie gegenüber {@code before} neue Verstösse erzeugt (heute oder an einem
     * künftigen Stichtag). Die Angaben in der Ablehnung sind auf den Berechtigungsbereich der handelnden Person
     * beschränkt: Konten, die sie nach ADR-0008 sehen darf, werden mit Benutzername und den in ihrem Bereich
     * liegenden Zuweisungen genannt; übrige Konten nur als Anzahl je Regel und Stichtag.
     */
    public void assertNoNewViolations(Map<String, TimedViolation> before, LocalDate from, AuthorizationService authz,
                                      String code, String message) {
        Map<String, TimedViolation> after = allViolations(from);
        List<TimedViolation> created = after.entrySet().stream()
                .filter(e -> !before.containsKey(e.getKey())).map(Map.Entry::getValue).toList();
        if (created.isEmpty()) {
            return;
        }
        boolean seesAll = authz.holdsTenantWide(Permission.IAM_ASSIGN) || authz.holdsTenantWide(Permission.IAM_USER_ADMIN);
        StructureSnapshot today = authz.todaySnapshot();
        List<Map<String, Object>> visible = new ArrayList<>();
        Map<String, Integer> hidden = new TreeMap<>();
        for (TimedViolation v : created) {
            var assignments = repo.listAssignmentsOfUser(tenant.tenantId(), v.userId()).stream()
                    .filter(a -> a.revokedAt() == null).toList();
            var inScope = assignments.stream()
                    .filter(a -> seesAll || (a.orgUnitId() != null && authz.allowsIn(Permission.IAM_ASSIGN, a.orgUnitId(), today)))
                    .map(a -> a.id().toString()).toList();
            if (seesAll || !inScope.isEmpty()) {
                Map<String, Object> d = new LinkedHashMap<>();
                d.put("username", repo.findUser(tenant.tenantId(), v.userId()).map(IamRepository.UserRow::username).orElse("?"));
                d.put("rule", v.rule());
                d.put("firstDate", v.firstDate().toString());
                d.put("assignmentsInYourScope", inScope);
                visible.add(d);
            } else {
                hidden.merge(v.rule() + " ab " + v.firstDate(), 1, Integer::sum);
            }
        }
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("conflicts", visible);
        details.put("accountsOutsideYourScope", hidden);
        Set<String> rules = new TreeSet<>(created.stream().map(TimedViolation::rule).toList());
        throw DomainException.conflict(code, message + " Betroffene Regeln: " + rules + ".", details);
    }
}
