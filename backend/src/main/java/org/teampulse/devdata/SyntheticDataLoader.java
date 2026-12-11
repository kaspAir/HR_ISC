package org.teampulse.devdata;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.TeamPulseProperties;
import org.teampulse.common.TenantContext;
import org.teampulse.iam.GrantEvaluator;
import org.teampulse.iam.IamRepository;
import org.teampulse.org.OrgRepository;
import tools.jackson.databind.ObjectMapper;

import java.io.File;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Lädt synthetische Testdaten aus einer JSON-Datei (nur Entwicklung/Test, O-04/O-06).
 * Aktiv nur, wenn {@code teampulse.dev-seed.file} gesetzt ist und noch keine Organisationseinheit existiert.
 * Der Datensatz enthält keine realen Personen; organisationsspezifische Bezeichnungen stehen nur in der Datei.
 */
@Component
@Order(2)
public class SyntheticDataLoader implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(SyntheticDataLoader.class);

    public record SeedType(String key, String labelDe, String labelFr, String labelIt, String labelEn,
                           boolean maySurveyUnit, int sortOrder) {
    }

    public record SeedUnit(String ref, String type, String name, String sizeBand, List<SeedUnit> children) {
    }

    public record SeedAssignment(String role, String unit, boolean inherit) {
    }

    public record SeedUser(String username, String displayName, List<SeedAssignment> assignments) {
    }

    public record SeedFile(String description, LocalDate validFrom, List<SeedType> types, List<SeedUnit> units,
                           List<SeedUser> users) {
    }

    private final TeamPulseProperties props;
    private final TenantContext tenant;
    private final OrgRepository org;
    private final IamRepository iam;
    private final AuditService audit;
    private final ObjectMapper mapper;
    private final Clock clock;

    public SyntheticDataLoader(TeamPulseProperties props, TenantContext tenant, OrgRepository org, IamRepository iam,
                               AuditService audit, ObjectMapper mapper, Clock clock) {
        this.props = props;
        this.tenant = tenant;
        this.org = org;
        this.iam = iam;
        this.audit = audit;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String file = props.devSeed() == null ? null : props.devSeed().file();
        if (file == null || file.isBlank()) {
            return;
        }
        UUID t = tenant.tenantId();
        if (!org.versionsAt(t, LocalDate.now(clock)).isEmpty() || !org.listTypes(t).isEmpty()) {
            LOG.info("Synthetische Daten: Struktur vorhanden – nichts geladen.");
            return;
        }
        SeedFile seed = mapper.readValue(new File(file), SeedFile.class);
        load(seed);
    }

    public void load(SeedFile seed) {
        UUID t = tenant.tenantId();
        Actor actor = Actor.system("synthetische-testdaten");
        LocalDate from = seed.validFrom() == null ? LocalDate.now(clock) : seed.validFrom();
        Map<String, UUID> types = new HashMap<>();
        for (SeedType st : seed.types()) {
            var row = new OrgRepository.TypeRow(UUID.randomUUID(), st.key(), st.labelDe(), st.labelFr(), st.labelIt(),
                    st.labelEn(), st.maySurveyUnit(), st.sortOrder(), true);
            org.insertType(t, row);
            types.put(st.key(), row.id());
        }
        UUID hierarchy = org.defaultHierarchy(t);
        Map<String, UUID> units = new HashMap<>();
        List<SeedUnit> queue = new ArrayList<>(seed.units());
        Map<SeedUnit, UUID> parents = new HashMap<>();
        while (!queue.isEmpty()) {
            SeedUnit u = queue.remove(0);
            UUID id = UUID.randomUUID();
            org.insertUnit(t, id, hierarchy);
            org.insertVersion(t, new OrgRepository.VersionRow(UUID.randomUUID(), id, hierarchy, from, null,
                    parents.get(u), types.get(u.type()), u.name(), u.ref(), u.sizeBand(), "ACTIVE", "CREATE",
                    "Synthetische Testdaten", null, null));
            units.put(u.ref(), id);
            if (u.children() != null) {
                for (SeedUnit c : u.children()) {
                    parents.put(c, id);
                    queue.add(c);
                }
            }
        }
        var snapshot = org.snapshot(t, from);
        if (!snapshot.violations().isEmpty()) {
            throw new IllegalStateException("Synthetische Struktur ungültig: " + snapshot.violations());
        }
        for (SeedUser su : seed.users()) {
            UUID uid = UUID.randomUUID();
            iam.insertUser(t, uid, su.username(), su.displayName(), null);
            for (SeedAssignment sa : su.assignments()) {
                var role = iam.findRoleByKey(t, sa.role()).orElseThrow(
                        () -> new IllegalStateException("Unbekannte Rolle im Testdatensatz: " + sa.role()));
                UUID scope = sa.unit() == null ? null : units.get(sa.unit());
                if (sa.unit() != null && scope == null) {
                    throw new IllegalStateException("Unbekannte Einheit im Testdatensatz: " + sa.unit());
                }
                iam.insertAssignment(t, new IamRepository.AssignmentRow(UUID.randomUUID(), uid, role.id(), scope,
                        scope != null && sa.inherit(), from, null, null, "Synthetische Testdaten", null, null, null));
            }
            var violations = GrantEvaluator.sodViolations(iam.grantsOfUser(t, uid), snapshot, true);
            if (!violations.isEmpty()) {
                throw new IllegalStateException("Testdatensatz verletzt SoD für " + su.username() + ": " + violations);
            }
        }
        audit.record(t, actor, "SYNTHETIC_DATA_LOADED", "tenant", t,
                Map.of("units", units.size(), "users", seed.users().size(), "types", types.size()));
        LOG.info("Synthetische Daten geladen: {} Einheiten, {} Benutzer.", units.size(), seed.users().size());
    }
}
