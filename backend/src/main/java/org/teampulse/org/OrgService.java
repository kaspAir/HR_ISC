package org.teampulse.org;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.DomainException;
import org.teampulse.common.StructureSnapshot;
import org.teampulse.common.TenantContext;
import org.teampulse.iam.AuthorizationService;
import org.teampulse.iam.CurrentUser;
import org.teampulse.iam.Permission;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;

/**
 * Generisches Organisationsmanagement (ORG-01…06): beliebig tiefe Hierarchien, zeitabhängige
 * Versionen, Verschieben und Archivieren mit Stichtag, Verhinderung unzulässiger Strukturen.
 */
@Service
public class OrgService {

    private static final Pattern TYPE_KEY = Pattern.compile("^[A-Z0-9_]{2,40}$");
    private static final Set<String> SIZE_BANDS = Set.of("1-4", "5-9", "10-14", "15-19", "20+");

    private final OrgRepository repo;
    private final AuthorizationService authz;
    private final AuditService audit;
    private final TenantContext tenant;
    private final org.teampulse.common.InvariantLockRepository invariantLock;
    private final org.teampulse.iam.SodGuard sod;

    public OrgService(OrgRepository repo, AuthorizationService authz, AuditService audit, TenantContext tenant,
                      org.teampulse.common.InvariantLockRepository invariantLock, org.teampulse.iam.SodGuard sod) {
        this.repo = repo;
        this.authz = authz;
        this.audit = audit;
        this.tenant = tenant;
        this.invariantLock = invariantLock;
        this.sod = sod;
    }

    private UUID t() {
        return tenant.tenantId();
    }

    private Actor actor() {
        CurrentUser u = authz.currentUser();
        return new Actor(u.id(), u.username());
    }

    // ================= Typen =================

    public List<OrgRepository.TypeRow> listTypes() {
        authz.requireAnywhere(Permission.ORG_READ);
        return repo.listTypes(t());
    }

    @Transactional
    public OrgRepository.TypeRow createType(OrgRepository.TypeRow in) {
        authz.requireTenantWide(Permission.ORG_EDIT);
        String key = in.key() == null ? "" : in.key().trim().toUpperCase();
        if (!TYPE_KEY.matcher(key).matches()) {
            throw DomainException.invalid("TYPE_KEY_INVALID", "Schlüssel: 2–40 Zeichen A–Z, 0–9, _.");
        }
        requireLabel(in.labelDe());
        if (repo.findTypeByKey(t(), key).isPresent()) {
            throw DomainException.conflict("TYPE_KEY_TAKEN", "Typschlüssel ist bereits vergeben.");
        }
        var row = new OrgRepository.TypeRow(UUID.randomUUID(), key, in.labelDe().trim(), trim(in.labelFr()),
                trim(in.labelIt()), trim(in.labelEn()), in.maySurveyUnit(), in.sortOrder(), true);
        repo.insertType(t(), row);
        audit.record(t(), actor(), "ORG_TYPE_CREATED", "org_unit_type", row.id(), typeDetails(row));
        return row;
    }

    @Transactional
    public OrgRepository.TypeRow updateType(UUID id, OrgRepository.TypeRow in) {
        authz.requireTenantWide(Permission.ORG_EDIT);
        var before = repo.findType(t(), id).orElseThrow(() -> DomainException.notFound("Organisationstyp"));
        requireLabel(in.labelDe());
        var row = new OrgRepository.TypeRow(id, before.key(), in.labelDe().trim(), trim(in.labelFr()),
                trim(in.labelIt()), trim(in.labelEn()), in.maySurveyUnit(), in.sortOrder(), in.active());
        repo.updateType(t(), row);
        audit.record(t(), actor(), "ORG_TYPE_UPDATED", "org_unit_type", id,
                map("before", typeDetails(before), "after", typeDetails(row)));
        return row;
    }

    // ================= Lesen =================

    public record UnitView(OrgRepository.VersionRow version, boolean canEdit) {
    }

    /** Struktur zum Stichtag, gefiltert auf den Lesebereich der angemeldeten Person. */
    public List<UnitView> structureAt(LocalDate requestedDate) {
        authz.requireAnywhere(Permission.ORG_READ);
        LocalDate date = requestedDate == null ? authz.today() : requestedDate;
        StructureSnapshot today = authz.todaySnapshot();
        // Sichtbarkeit richtet sich nach der aktuellen Verantwortung (E-06), angewendet auf die damalige Struktur.
        Set<UUID> readable = authz.coveredUnits(Permission.ORG_READ, today);
        Set<UUID> editable = authz.coveredUnits(Permission.ORG_EDIT, today);
        boolean tenantRead = authz.holdsTenantWide(Permission.ORG_READ);
        boolean tenantEdit = authz.holdsTenantWide(Permission.ORG_EDIT);
        return repo.versionsAt(t(), date).stream()
                .filter(v -> tenantRead || readable.contains(v.orgUnitId()))
                .map(v -> new UnitView(v, tenantEdit || editable.contains(v.orgUnitId())))
                .toList();
    }

    public List<OrgRepository.VersionRow> history(UUID unitId) {
        authz.require(Permission.ORG_READ, unitId);
        var h = repo.history(t(), unitId);
        if (h.isEmpty()) {
            throw DomainException.notFound("Organisationseinheit");
        }
        return h;
    }

    // ================= Ändern =================

    public record UnitInput(UUID parentId, UUID typeId, String name, String externalRef, String sizeBand,
                            LocalDate effectiveDate, String reason) {
    }

    @Transactional
    public OrgRepository.VersionRow create(UnitInput in) {
        lockInvariants();
        // Wurzeleinheiten nur mit mandantenweitem Recht, sonst Recht auf der übergeordneten Einheit.
        authz.require(Permission.ORG_EDIT, in.parentId());
        LocalDate d = effective(in.effectiveDate());
        validateContent(in.typeId(), in.name(), in.sizeBand());
        requireExisting(in.parentId());
        var sodBefore = sod.allViolations(authz.today());
        UUID hierarchy = repo.defaultHierarchy(t());
        UUID id = UUID.randomUUID();
        repo.insertUnit(t(), id, hierarchy);
        var v = new OrgRepository.VersionRow(UUID.randomUUID(), id, hierarchy, d, null, in.parentId(), in.typeId(),
                in.name().trim(), trim(in.externalRef()), blank(in.sizeBand()), "ACTIVE", "CREATE",
                trim(in.reason()), authz.currentUser().id(), null);
        repo.insertVersion(t(), v);
        validateStructureFrom(d);
        assertNoNewSod(sodBefore);
        audit.record(t(), actor(), "ORG_UNIT_CREATED", "org_unit", id, versionDetails(v));
        return repo.openVersion(t(), id).orElseThrow();
    }

    @Transactional
    public OrgRepository.VersionRow update(UUID unitId, UnitInput in) {
        lockInvariants();
        authz.require(Permission.ORG_EDIT, unitId);
        validateContent(in.typeId(), in.name(), in.sizeBand());
        return change(unitId, in.effectiveDate(), "UPDATE", in.reason(), cur -> new OrgRepository.VersionRow(
                cur.versionId(), cur.orgUnitId(), cur.hierarchyId(), cur.validFrom(), null, cur.parentId(),
                in.typeId(), in.name().trim(), trim(in.externalRef()), blank(in.sizeBand()), cur.status(),
                "UPDATE", trim(in.reason()), null, null));
    }

    @Transactional
    public OrgRepository.VersionRow move(UUID unitId, UUID newParentId, LocalDate effectiveDate, String reason) {
        lockInvariants();
        // Verschieben betrifft den ganzen Teilbaum ⇒ Recht auf allen Nachfahren nötig (B-003)
        authz.requireSubtree(Permission.ORG_EDIT, unitId);
        authz.require(Permission.ORG_EDIT, newParentId); // null = Wurzel ⇒ mandantenweites Recht nötig
        requireExisting(newParentId);
        if (unitId.equals(newParentId)) {
            throw DomainException.conflict("CYCLE", "Eine Einheit kann nicht unter sich selbst verschoben werden.");
        }
        return change(unitId, effectiveDate, "MOVE", reason, cur -> new OrgRepository.VersionRow(
                cur.versionId(), cur.orgUnitId(), cur.hierarchyId(), cur.validFrom(), null, newParentId,
                cur.typeId(), cur.name(), cur.externalRef(), cur.sizeBand(), cur.status(), "MOVE",
                trim(reason), null, null));
    }

    @Transactional
    public OrgRepository.VersionRow archive(UUID unitId, LocalDate effectiveDate, String reason) {
        lockInvariants();
        authz.require(Permission.ORG_EDIT, unitId);
        return change(unitId, effectiveDate, "ARCHIVE", reason, cur -> new OrgRepository.VersionRow(
                cur.versionId(), cur.orgUnitId(), cur.hierarchyId(), cur.validFrom(), null, cur.parentId(),
                cur.typeId(), cur.name(), cur.externalRef(), cur.sizeBand(), "ARCHIVED", "ARCHIVE",
                trim(reason), null, null));
    }

    /**
     * Hängt eine Änderung am Ende der Zeitachse an (E-29): Die offene Version endet am Stichtag,
     * eine neue Version beginnt. Gleicher Stichtag ⇒ Ersetzen der Tagesversion. Danach werden
     * alle betroffenen Stichtage auf strukturelle Invarianten geprüft.
     */
    private OrgRepository.VersionRow change(UUID unitId, LocalDate effectiveDate, String kind, String reason,
                                            UnaryOperator<OrgRepository.VersionRow> mutator) {
        LocalDate d = effective(effectiveDate);
        var sodBefore = sod.allViolations(authz.today());
        var cur = repo.openVersion(t(), unitId).orElseThrow(() -> DomainException.notFound("Organisationseinheit"));
        if (!cur.active()) {
            throw DomainException.conflict("UNIT_ARCHIVED", "Archivierte Einheiten können nicht mehr geändert werden.");
        }
        if (d.isBefore(cur.validFrom())) {
            throw DomainException.conflict("RETROACTIVE_CHANGE",
                    "Der Stichtag liegt vor dem Beginn der aktuellen Version (" + cur.validFrom()
                            + "). Rückwirkende Einfügungen sind nicht zulässig.");
        }
        var next = mutator.apply(cur);
        UUID by = authz.currentUser().id();
        OrgRepository.VersionRow written;
        if (d.equals(cur.validFrom())) {
            written = new OrgRepository.VersionRow(cur.versionId(), unitId, cur.hierarchyId(), d, null,
                    next.parentId(), next.typeId(), next.name(), next.externalRef(), next.sizeBand(), next.status(),
                    "CREATE".equals(cur.changeKind()) && !"ARCHIVE".equals(kind) ? "CREATE" : kind,
                    trim(reason), by, null);
            repo.replaceVersionContent(t(), written);
        } else {
            repo.closeVersion(t(), cur.versionId(), d);
            written = new OrgRepository.VersionRow(UUID.randomUUID(), unitId, cur.hierarchyId(), d, null,
                    next.parentId(), next.typeId(), next.name(), next.externalRef(), next.sizeBand(), next.status(),
                    kind, trim(reason), by, null);
            repo.insertVersion(t(), written);
        }
        validateStructureFrom(d);
        assertNoNewSod(sodBefore);
        audit.record(t(), actor(), "ORG_UNIT_" + kind, "org_unit", unitId,
                map("effectiveDate", d.toString(), "before", versionDetails(cur), "after", versionDetails(written)));
        authz.invalidate();
        return repo.openVersion(t(), unitId).orElseThrow();
    }

    /** N-1: Sperre zuerst; danach lesen alle Prüfungen den Zustand nach der Sperre. */
    private void lockInvariants() {
        invariantLock.acquire(t());
        authz.invalidate();
    }

    /**
     * E-30b / N-3: Strukturänderungen, die heute oder an einem bereits geplanten künftigen Stichtag eine unzulässige
     * Berechtigungskombination erzeugen, werden abgelehnt – mit auf den eigenen Bereich beschränkten Angaben.
     */
    private void assertNoNewSod(java.util.Map<String, org.teampulse.iam.SodGuard.TimedViolation> before) {
        sod.assertNoNewViolations(before, authz.today(), authz, "SOD_STRUCTURE",
                "Die Strukturänderung würde unzulässige Berechtigungskombinationen erzeugen.");
    }

    /** Prüft die Struktur an jedem Änderungsstichtag ab d (Zyklen, fehlende/archivierte Eltern). */
    private void validateStructureFrom(LocalDate d) {
        Set<LocalDate> dates = new TreeSet<>(repo.changeDatesFrom(t(), d));
        dates.add(d);
        for (LocalDate date : dates) {
            List<String> v = repo.snapshot(t(), date).violations();
            if (!v.isEmpty()) {
                String first = v.get(0);
                String code = first.substring(0, first.indexOf(':'));
                throw DomainException.conflict(code, switch (code) {
                    case "CYCLE" -> "Die Änderung würde einen Zyklus erzeugen (Stichtag " + date + ").";
                    case "PARENT_MISSING" -> "Die übergeordnete Einheit existiert am " + date + " nicht.";
                    case "ACTIVE_UNDER_ARCHIVED" ->
                            "Aktive Einheiten dürfen nicht unter archivierten Einheiten liegen (Stichtag " + date
                                    + "). Untereinheiten zuerst verschieben oder archivieren.";
                    case "HIERARCHY_MISMATCH" -> "Einheiten verschiedener Hierarchien können nicht verbunden werden.";
                    default -> "Unzulässige Struktur (" + first + ").";
                });
            }
        }
    }

    private void validateContent(UUID typeId, String name, String sizeBand) {
        if (name == null || name.isBlank() || name.trim().length() > 200) {
            throw DomainException.invalid("NAME_INVALID", "Name ist erforderlich (max. 200 Zeichen).");
        }
        var type = typeId == null ? null : repo.findType(t(), typeId).orElse(null);
        if (type == null || !type.active()) {
            throw DomainException.invalid("TYPE_INVALID", "Gültiger, aktiver Organisationstyp ist erforderlich.");
        }
        if (sizeBand != null && !sizeBand.isBlank() && !SIZE_BANDS.contains(sizeBand)) {
            throw DomainException.invalid("SIZE_BAND_INVALID", "Grössenband muss eines von " + SIZE_BANDS + " sein.");
        }
    }

    private void requireExisting(UUID unitId) {
        if (unitId != null && !repo.unitExists(t(), unitId)) {
            throw DomainException.invalid("PARENT_MISSING", "Die übergeordnete Einheit existiert nicht.");
        }
    }

    private LocalDate effective(LocalDate d) {
        return d == null ? authz.today() : d;
    }

    // ================= Hilfen =================

    private static void requireLabel(String s) {
        if (s == null || s.isBlank()) {
            throw DomainException.invalid("LABEL_REQUIRED", "Deutsche Bezeichnung ist erforderlich.");
        }
    }

    private static String trim(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    private static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put((String) kv[i], kv[i + 1]);
        }
        return m;
    }

    private static Map<String, Object> typeDetails(OrgRepository.TypeRow r) {
        return map("key", r.key(), "labelDe", r.labelDe(), "maySurveyUnit", r.maySurveyUnit(), "active", r.active());
    }

    private static Map<String, Object> versionDetails(OrgRepository.VersionRow v) {
        return map("validFrom", String.valueOf(v.validFrom()),
                "parentId", v.parentId() == null ? null : v.parentId().toString(),
                "typeId", String.valueOf(v.typeId()), "name", v.name(), "externalRef", v.externalRef(),
                "sizeBand", v.sizeBand(), "status", v.status());
    }
}
