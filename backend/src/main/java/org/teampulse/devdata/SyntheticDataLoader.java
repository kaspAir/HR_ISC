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
import org.teampulse.questionnaire.QnrModel;
import org.teampulse.questionnaire.QuestionnaireRepository;
import org.teampulse.questionnaire.QuestionnaireService;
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

    public record SeedCategory(String owner, String key, String labelDe, String labelFr, Integer sortOrder) {
    }

    public record SeedQuestion(String owner, String key, String category, String textDe, String polarity) {
    }

    public record SeedItem(String question, Boolean binding) {
    }

    public record SeedQuestionnaire(String owner, String name, List<SeedItem> items) {
    }

    /** Synthetische Beispielfragen (O-06) – Daten, nicht Programmcode. */
    public record SeedQnr(String note, List<SeedCategory> categories, List<SeedQuestion> questions,
                          List<SeedQuestionnaire> questionnaires) {
    }

    public record SeedFile(String description, LocalDate validFrom, List<SeedType> types, List<SeedUnit> units,
                           List<SeedUser> users, SeedQnr questionnaire) {
    }

    private final TeamPulseProperties props;
    private final TenantContext tenant;
    private final OrgRepository org;
    private final IamRepository iam;
    private final AuditService audit;
    private final ObjectMapper mapper;
    private final Clock clock;
    private final QuestionnaireRepository qnr;

    public SyntheticDataLoader(TeamPulseProperties props, TenantContext tenant, OrgRepository org, IamRepository iam,
                               AuditService audit, ObjectMapper mapper, Clock clock,
                               QuestionnaireRepository qnr) {
        this.qnr = qnr;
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
        int questions = seed.questionnaire() == null ? 0 : loadQuestionnaire(seed.questionnaire(), units);
        audit.record(t, actor, "SYNTHETIC_DATA_LOADED", "tenant", t,
                Map.of("units", units.size(), "users", seed.users().size(), "types", types.size(), "questions", questions));
        LOG.info("Synthetische Daten geladen: {} Einheiten, {} Benutzer, {} Beispielfragen.", units.size(),
                seed.users().size(), questions);
    }

    private int loadQuestionnaire(SeedQnr s, Map<String, UUID> units) {
        UUID t = tenant.tenantId();
        java.util.function.Function<String, UUID> owner = ref -> {
            if (ref == null) return null;
            UUID u = units.get(ref);
            if (u == null) throw new IllegalStateException("Unbekannte Einheit im Testdatensatz: " + ref);
            return u;
        };
        Map<String, UUID> categories = new HashMap<>();
        for (var c : s.categories()) {
            UUID id = UUID.randomUUID();
            qnr.insertCategory(t, new QnrModel.Category(id, owner.apply(c.owner()), c.key(),
                    new QnrModel.Labels(c.labelDe(), c.labelFr(), null, null),
                    c.sortOrder() == null ? 0 : c.sortOrder(), QnrModel.Status.ACTIVE), null);
            categories.put(c.key(), id);
        }
        Map<String, QnrModel.QuestionVersion> versions = new HashMap<>();
        for (var q : s.questions()) {
            var question = new QnrModel.Question(UUID.randomUUID(), q.key(), owner.apply(q.owner()),
                    QnrModel.Status.ACTIVE, null);
            qnr.insertQuestion(t, question, null);
            var content = new QnrModel.QuestionContent(
                    new QnrModel.Labels(q.textDe(), null, null, null),
                    new QnrModel.Labels(null, null, null, null), categories.get(q.category()),
                    QnrModel.Polarity.valueOf(q.polarity()), true);
            var v = new QnrModel.QuestionVersion(UUID.randomUUID(), question.id(), 1,
                    QnrModel.VersionStatus.PUBLISHED, content,
                    QnrModel.SCALE_AGREEMENT_1_5,
                    QuestionnaireService.hash(content), null, null,
                    java.time.Instant.now(clock), null);
            qnr.insertVersion(t, v);
            versions.put(q.key(), v);
        }
        for (var qn : s.questionnaires()) {
            UUID o = owner.apply(qn.owner());
            var questionnaire = new QnrModel.Questionnaire(UUID.randomUUID(), o,
                    o == null ? "CORE" : "SUPPLEMENT", qn.name(), QnrModel.Status.ACTIVE);
            qnr.insertQuestionnaire(t, questionnaire, null);
            UUID vid = UUID.randomUUID();
            // Positionen zuerst als Entwurf einfügen, danach veröffentlichen (Trigger schützt veröffentlichte Versionen)
            qnr.insertQuestionnaireVersion(t, new QnrModel.QuestionnaireVersion(vid,
                    questionnaire.id(), 1, QnrModel.VersionStatus.DRAFT, null, null, null, null, null));
            List<QnrModel.Item> items = new ArrayList<>();
            int pos = 0;
            for (var it : qn.items()) {
                var v = versions.get(it.question());
                items.add(new QnrModel.Item(v.id(), v.questionId(), pos++,
                        Boolean.TRUE.equals(it.binding())));
            }
            qnr.replaceItems(t, vid, items);
            qnr.publishQuestionnaireVersion(t, vid, "synthetisch-" + vid, null);
        }
        return versions.size();
    }
}
