package org.teampulse.questionnaire;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.AccessDeniedProblem;
import org.teampulse.common.CanonicalJson;
import org.teampulse.common.DomainException;
import org.teampulse.common.Sha256;
import org.teampulse.common.StructureSnapshot;
import org.teampulse.common.StructureSnapshotProvider;
import org.teampulse.common.TenantContext;
import org.teampulse.iam.AuthorizationService;
import org.teampulse.iam.AuthorizationTracker;
import org.teampulse.iam.CurrentUser;
import org.teampulse.iam.Permission;
import org.teampulse.questionnaire.QnrModel.*;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Fragebogenmanagement (Inkrement 2.1, Dok. 04).
 *
 * <p>Berechtigungen (serverseitig, entlang der Hierarchie):
 * <ul>
 *   <li>Kern (Kategorien, Fragen, Kernfragebogen): {@code QNR_EDIT_CORE} mandantenweit.</li>
 *   <li>Zusatz einer OE X: {@code QNR_EDIT_SUPPLEMENT} auf X (Vererbung gemäss Zuweisung).</li>
 *   <li>Lesen Kern: Kern- oder Zusatzbearbeitung bzw. Kampagnenverwaltung irgendwo.</li>
 *   <li>Lesen Zusatz/Vorschau von X: Zusatzbearbeitung oder Kampagnenverwaltung auf X, oder Kernbearbeitung.</li>
 * </ul>
 * Veröffentlichte Versionen sind unveränderlich (Dienst und DB-Trigger, FB-06). Inhaltliche Änderungen erzeugen neue
 * Versionen (FB-04); Vergleichbarkeit nur über {@link ComparabilityService} (E-11).
 */
@Service
public class QuestionnaireService {

    static final Pattern QUESTION_KEY = Pattern.compile("^[A-Z0-9][A-Z0-9_.]{1,59}$");
    static final Pattern CATEGORY_KEY = Pattern.compile("^[A-Z0-9_]{2,40}$");
    /** Hinweisgrenze für die Länge eines effektiven Fragebogens (Dok. 04 §2); blockierend erst bei Kampagnen. */
    public static final int RECOMMENDED_MAX_QUESTIONS = 25;

    private final QuestionnaireRepository repo;
    private final AuthorizationService authz;
    private final AuditService audit;
    private final TenantContext tenant;
    private final StructureSnapshotProvider structure;
    private final org.teampulse.org.OrgRepository orgRepo;

    public QuestionnaireService(QuestionnaireRepository repo, AuthorizationService authz, AuditService audit,
                                TenantContext tenant, StructureSnapshotProvider structure,
                                org.teampulse.org.OrgRepository orgRepo) {
        this.orgRepo = orgRepo;
        this.repo = repo;
        this.authz = authz;
        this.audit = audit;
        this.tenant = tenant;
        this.structure = structure;
    }

    private UUID t() {
        return tenant.tenantId();
    }

    private Actor actor() {
        CurrentUser u = authz.currentUser();
        return new Actor(u.id(), u.username());
    }

    // ===================== Berechtigungen =====================

    boolean canEditCore() {
        return authz.holdsTenantWide(Permission.QNR_EDIT_CORE);
    }

    boolean canEditOwner(UUID owner) {
        return owner == null ? canEditCore() : authz.allows(Permission.QNR_EDIT_SUPPLEMENT, owner);
    }

    boolean canReadOwner(UUID owner) {
        if (canEditCore()) return true;
        if (owner == null) {
            LocalDate d = authz.today();
            return authz.currentGrants().stream().anyMatch(g -> g.validOn(d)
                    && (g.permissions().contains(Permission.QNR_EDIT_SUPPLEMENT) || g.permissions().contains(Permission.CAMPAIGN_MANAGE)));
        }
        return authz.allows(Permission.QNR_EDIT_SUPPLEMENT, owner) || authz.allows(Permission.CAMPAIGN_MANAGE, owner);
    }

    void requireEdit(UUID owner) {
        AuthorizationTracker.markChecked();
        if (!canEditOwner(owner)) throw new AccessDeniedProblem();
    }

    void requireRead(UUID owner) {
        AuthorizationTracker.markChecked();
        if (!canReadOwner(owner)) throw new AccessDeniedProblem();
    }

    public record Scope(boolean canEditCore, boolean canReadCore, List<UUID> editableUnits, List<UUID> readableUnits) {
    }

    /** Für die Oberfläche: wo darf die angemeldete Person lesen/bearbeiten? (bereichsgefiltert) */
    public Scope scope() {
        AuthorizationTracker.markChecked();
        StructureSnapshot s = authz.todaySnapshot();
        boolean core = canEditCore();
        Set<UUID> edit = authz.coveredUnits(Permission.QNR_EDIT_SUPPLEMENT, s);
        Set<UUID> read = new HashSet<>(edit);
        read.addAll(authz.coveredUnits(Permission.CAMPAIGN_MANAGE, s));
        if (core) {
            // Kernbearbeitung darf alle Zusatzfragebogen lesen (nicht bearbeiten)
            s.nodes().forEach(n -> read.add(n.id()));
        }
        boolean readCore = canReadOwner(null);
        if (!readCore && read.isEmpty()) {
            // Ohne jedes Fragebogen- oder Kampagnenrecht keine Auskunft (Default-Deny)
            throw new AccessDeniedProblem();
        }
        return new Scope(core, readCore, List.copyOf(edit), List.copyOf(read));
    }

    // ===================== Kategorien =====================

    public List<Category> categories(UUID owner, boolean includeInherited) {
        requireRead(owner);
        Set<UUID> owners = new HashSet<>();
        owners.add(owner);
        if (includeInherited && owner != null) {
            owners.addAll(authz.todaySnapshot().ancestorsOrSelf(owner));
            owners.add(null);
        }
        return repo.categories(t()).stream().filter(c -> owners.contains(c.ownerOrgUnitId())).toList();
    }

    @Transactional
    public Category createCategory(UUID owner, String key, Labels labels, int sortOrder) {
        requireEdit(owner);
        requireActiveUnit(owner);
        String k = key == null ? "" : key.trim().toUpperCase();
        if (!CATEGORY_KEY.matcher(k).matches()) {
            throw DomainException.invalid("CATEGORY_KEY_INVALID", "Schlüssel: 2–40 Zeichen A–Z, 0–9, _.");
        }
        requireLabel(labels);
        var c = new Category(UUID.randomUUID(), owner, k, trim(labels), sortOrder, Status.ACTIVE);
        try {
            repo.insertCategory(t(), c, authz.currentUser().id());
        } catch (org.springframework.dao.DuplicateKeyException e) {
            throw DomainException.conflict("CATEGORY_KEY_TAKEN", "Kategorieschlüssel ist in diesem Bereich bereits vergeben.");
        }
        audit.record(t(), actor(), "QNR_CATEGORY_CREATED", "question_category", c.id(),
                map("owner", str(owner), "key", k, "labelDe", c.labels().de(), "sortOrder", sortOrder));
        return c;
    }

    @Transactional
    public Category updateCategory(UUID id, Labels labels, Integer sortOrder, Boolean archived) {
        var before = repo.category(t(), id).orElse(null);
        if (before == null) {
            throw notFoundOrDenied("Kategorie");
        }
        requireEdit(before.ownerOrgUnitId());
        Labels l = labels == null ? before.labels() : trim(labels);
        requireLabel(l);
        Status st = archived == null ? before.status() : (archived ? Status.ARCHIVED : Status.ACTIVE);
        var after = new Category(id, before.ownerOrgUnitId(), before.key(), l, sortOrder == null ? before.sortOrder() : sortOrder, st);
        repo.updateCategory(t(), after);
        audit.record(t(), actor(), st == Status.ARCHIVED && before.status() == Status.ACTIVE ? "QNR_CATEGORY_ARCHIVED"
                : "QNR_CATEGORY_UPDATED", "question_category", id,
                map("labelDe", l.de(), "sortOrder", after.sortOrder(), "status", st.name()));
        return after;
    }

    // ===================== Fragen =====================

    public record QuestionView(Question question, List<QuestionVersion> versions) {
        public QuestionVersion latestPublished() {
            QuestionVersion r = null;
            for (var v : versions) if (v.published()) r = v;
            return r;
        }

        public QuestionVersion draft() {
            return versions.stream().filter(v -> !v.published()).findFirst().orElse(null);
        }
    }

    public List<QuestionView> questions(UUID owner) {
        requireRead(owner);
        Map<UUID, List<QuestionVersion>> byQ = new HashMap<>();
        repo.allVersions(t()).forEach(v -> byQ.computeIfAbsent(v.questionId(), k -> new ArrayList<>()).add(v));
        return repo.questions(t()).stream()
                .filter(q -> java.util.Objects.equals(q.ownerOrgUnitId(), owner))
                .map(q -> new QuestionView(q, byQ.getOrDefault(q.id(), List.of())))
                .toList();
    }

    public QuestionView question(UUID id) {
        var q = repo.question(t(), id).orElse(null);
        if (q == null) throw notFoundOrDenied("Frage");
        requireRead(q.ownerOrgUnitId());
        return new QuestionView(q, repo.versionsOf(t(), id));
    }

    @Transactional
    public QuestionView createQuestion(UUID owner, String key, QuestionContent content) {
        requireEdit(owner);
        requireActiveUnit(owner);
        String k = key == null ? "" : key.trim().toUpperCase();
        if (!QUESTION_KEY.matcher(k).matches()) {
            throw DomainException.invalid("QUESTION_KEY_INVALID", "Schlüssel: 2–60 Zeichen A–Z, 0–9, Punkt, Unterstrich.");
        }
        if (repo.questionKeyExists(t(), k)) {
            throw DomainException.conflict("QUESTION_KEY_TAKEN", "Fragenschlüssel ist bereits vergeben (stabiler Identifikator).");
        }
        QuestionContent c = validateContent(owner, content);
        UUID by = authz.currentUser().id();
        var q = new Question(UUID.randomUUID(), k, owner, Status.ACTIVE, null);
        repo.insertQuestion(t(), q, by);
        var v = new QuestionVersion(UUID.randomUUID(), q.id(), 1, VersionStatus.DRAFT, c, QnrModel.SCALE_AGREEMENT_1_5,
                null, null, by, null, null);
        repo.insertVersion(t(), v);
        audit.record(t(), actor(), "QNR_QUESTION_CREATED", "question", q.id(),
                map("key", k, "owner", str(owner), "versionId", v.id().toString()));
        return question(q.id());
    }

    @Transactional
    public QuestionView updateDraft(UUID questionId, QuestionContent content) {
        var q = loadForEdit(questionId);
        repo.lockQuestion(t(), questionId);
        var draft = new QuestionView(q, repo.versionsOf(t(), questionId)).draft();
        if (draft == null) {
            throw DomainException.conflict("NO_DRAFT",
                    "Kein Entwurf vorhanden. Veröffentlichte Versionen sind unveränderlich – legen Sie eine neue Version an.");
        }
        QuestionContent c = validateContent(q.ownerOrgUnitId(), content);
        repo.updateDraftContent(t(), draft.id(), c);
        audit.record(t(), actor(), "QNR_QUESTION_DRAFT_UPDATED", "question_version", draft.id(),
                map("questionKey", q.key(), "versionNo", draft.versionNo(), "contentHash", hash(c)));
        return question(questionId);
    }

    @Transactional
    public QuestionView newVersion(UUID questionId) {
        var q = loadForEdit(questionId);
        repo.lockQuestion(t(), questionId);
        var view = new QuestionView(q, repo.versionsOf(t(), questionId));
        if (view.draft() != null) {
            throw DomainException.conflict("DRAFT_EXISTS", "Es besteht bereits ein Entwurf.");
        }
        var base = view.latestPublished();
        int no = view.versions().stream().mapToInt(QuestionVersion::versionNo).max().orElse(0) + 1;
        var v = new QuestionVersion(UUID.randomUUID(), questionId, no, VersionStatus.DRAFT, base.content(),
                base.scale(), null, null, authz.currentUser().id(), null, null);
        repo.insertVersion(t(), v);
        audit.record(t(), actor(), "QNR_QUESTION_VERSION_CREATED", "question_version", v.id(),
                map("questionKey", q.key(), "versionNo", no, "basedOn", base.id().toString()));
        return question(questionId);
    }

    @Transactional
    public QuestionView publish(UUID questionId) {
        var q = loadForEdit(questionId);
        repo.lockQuestion(t(), questionId);
        var draft = new QuestionView(q, repo.versionsOf(t(), questionId)).draft();
        if (draft == null) {
            throw DomainException.conflict("NO_DRAFT", "Kein Entwurf zum Veröffentlichen vorhanden.");
        }
        validateContent(q.ownerOrgUnitId(), draft.content());
        String h = hash(draft.content());
        repo.publishVersion(t(), draft.id(), h, authz.currentUser().id());
        audit.record(t(), actor(), "QNR_QUESTION_PUBLISHED", "question_version", draft.id(),
                map("questionKey", q.key(), "versionNo", draft.versionNo(), "contentHash", h,
                        "comparableWithEarlier", false));
        return question(questionId);
    }

    @Transactional
    public QuestionView discardDraft(UUID questionId) {
        var q = loadForEdit(questionId);
        repo.lockQuestion(t(), questionId);
        var view = new QuestionView(q, repo.versionsOf(t(), questionId));
        var draft = view.draft();
        if (draft == null) {
            throw DomainException.conflict("NO_DRAFT", "Kein Entwurf vorhanden.");
        }
        if (view.versions().size() == 1) {
            throw DomainException.conflict("ONLY_VERSION", "Die einzige Version einer Frage kann nicht verworfen werden – archivieren Sie die Frage.");
        }
        if (repo.versionUsedInQuestionnaire(t(), draft.id())) {
            throw DomainException.conflict("DRAFT_IN_USE", "Der Entwurf ist in einem Fragebogenentwurf enthalten.");
        }
        repo.deleteDraftVersion(t(), draft.id());
        audit.record(t(), actor(), "QNR_QUESTION_DRAFT_DISCARDED", "question_version", draft.id(),
                map("questionKey", q.key(), "versionNo", draft.versionNo()));
        return question(questionId);
    }

    @Transactional
    public QuestionView setArchived(UUID questionId, boolean archived) {
        var q = repo.question(t(), questionId).orElse(null);
        if (q == null) throw notFoundOrDenied("Frage");
        requireEdit(q.ownerOrgUnitId());
        repo.setQuestionStatus(t(), questionId, archived ? Status.ARCHIVED : Status.ACTIVE);
        audit.record(t(), actor(), archived ? "QNR_QUESTION_ARCHIVED" : "QNR_QUESTION_REACTIVATED", "question", questionId,
                map("questionKey", q.key()));
        return question(questionId);
    }

    private Question loadForEdit(UUID questionId) {
        var q = repo.question(t(), questionId).orElse(null);
        if (q == null) throw notFoundOrDenied("Frage");
        requireEdit(q.ownerOrgUnitId());
        if (q.status() == Status.ARCHIVED) {
            throw DomainException.conflict("QUESTION_ARCHIVED", "Archivierte Fragen können nicht mehr bearbeitet werden.");
        }
        return q;
    }

    private QuestionContent validateContent(UUID owner, QuestionContent c) {
        if (c == null || c.text() == null || c.text().de() == null || c.text().de().isBlank()
                || c.text().de().trim().length() > 500) {
            throw DomainException.invalid("TEXT_REQUIRED", "Fragetext (Deutsch) ist erforderlich (max. 500 Zeichen).");
        }
        if (c.categoryId() == null) {
            throw DomainException.invalid("CATEGORY_REQUIRED", "Kategorie ist erforderlich.");
        }
        var cat = repo.category(t(), c.categoryId()).orElseThrow(
                () -> DomainException.invalid("CATEGORY_INVALID", "Unbekannte Kategorie."));
        if (cat.status() != Status.ACTIVE) {
            throw DomainException.invalid("CATEGORY_ARCHIVED", "Die Kategorie ist archiviert.");
        }
        // Kernfragen nur in Kernkategorien; Zusatzfragen nur in Kategorien der eigenen OE oder ihrer Vorfahren (Dok. 04 §4)
        if (owner == null ? !cat.core()
                : cat.core() || !authz.todaySnapshot().isAncestorOrSelf(cat.ownerOrgUnitId(), owner)) {
            throw DomainException.invalid("CATEGORY_SCOPE",
                    owner == null ? "Kernfragen gehören in Kernkategorien." : "Zusatzfragen gehören in Kategorien der eigenen oder einer übergeordneten Einheit.");
        }
        Labels text = trim(c.text());
        Labels help = c.help() == null ? new Labels(null, null, null, null) : trim(c.help());
        return new QuestionContent(text, help, c.categoryId(), c.polarity() == null ? Polarity.POSITIVE : c.polarity(),
                c.allowNotApplicable());
    }

    public static String hash(QuestionContent c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("text", labelsMap(c.text()));
        m.put("help", labelsMap(c.help()));
        m.put("category", c.categoryId().toString());
        m.put("polarity", c.polarity().name());
        m.put("allowNotApplicable", c.allowNotApplicable());
        m.put("scale", QnrModel.SCALE_AGREEMENT_1_5);
        return Sha256.hex(CanonicalJson.write(m));
    }

    private static Map<String, Object> labelsMap(Labels l) {
        Map<String, Object> m = new HashMap<>();
        if (l == null) return m;
        m.put("de", l.de());
        m.put("fr", l.fr());
        m.put("it", l.it());
        m.put("en", l.en());
        return m;
    }

    // ===================== Fragebogen =====================

    public record QuestionnaireView(Questionnaire questionnaire, List<QuestionnaireVersion> versions,
                                    Map<UUID, List<Item>> items) {
    }

    public QuestionnaireView questionnaire(UUID owner) {
        requireRead(owner);
        var q = repo.questionnaireOf(t(), owner).orElse(null);
        if (q == null) {
            return new QuestionnaireView(null, List.of(), Map.of());
        }
        var versions = repo.questionnaireVersions(t(), q.id());
        Map<UUID, List<Item>> items = new LinkedHashMap<>();
        versions.forEach(v -> items.put(v.id(), repo.items(t(), v.id())));
        return new QuestionnaireView(q, versions, items);
    }

    @Transactional
    public QuestionnaireView createQuestionnaire(UUID owner, String name) {
        requireEdit(owner);
        requireActiveUnit(owner);
        if (repo.questionnaireOf(t(), owner).isPresent()) {
            throw DomainException.conflict("QUESTIONNAIRE_EXISTS", "Für diesen Bereich besteht bereits ein Fragebogen.");
        }
        String n = name == null || name.isBlank() ? (owner == null ? "Kernfragebogen" : "Zusatzfragebogen") : name.trim();
        UUID by = authz.currentUser().id();
        var q = new Questionnaire(UUID.randomUUID(), owner, owner == null ? "CORE" : "SUPPLEMENT", n, Status.ACTIVE);
        repo.insertQuestionnaire(t(), q, by);
        var v = new QuestionnaireVersion(UUID.randomUUID(), q.id(), 1, VersionStatus.DRAFT, null, null, by, null, null);
        repo.insertQuestionnaireVersion(t(), v);
        audit.record(t(), actor(), "QNR_QUESTIONNAIRE_CREATED", "questionnaire", q.id(), map("owner", str(owner), "name", n));
        return questionnaire(owner);
    }

    public record ItemInput(UUID questionVersionId, Boolean bindingForDescendants) {
    }

    /** Ersetzt den Inhalt des Entwurfs (Reihenfolge = Reihenfolge der Liste). */
    @Transactional
    public QuestionnaireView updateQuestionnaireDraft(UUID questionnaireId, List<ItemInput> input) {
        var q = loadQuestionnaireForEdit(questionnaireId);
        repo.lockQuestionnaire(t(), q.id());
        var draft = draftOf(q.id());
        List<Item> items = new ArrayList<>();
        Set<UUID> questionIds = new HashSet<>();
        int pos = 0;
        for (ItemInput in : input == null ? List.<ItemInput>of() : input) {
            if (in == null || in.questionVersionId() == null) {
                throw DomainException.invalid("QUESTION_VERSION_INVALID", "Frageversion fehlt.");
            }
            var v = repo.version(t(), in.questionVersionId()).orElseThrow(
                    () -> DomainException.invalid("QUESTION_VERSION_INVALID", "Unbekannte Frageversion."));
            var question = repo.question(t(), v.questionId()).orElseThrow();
            if (!java.util.Objects.equals(question.ownerOrgUnitId(), q.ownerOrgUnitId())) {
                // FB-03: Kernfragen gehören ausschliesslich in den Kernfragebogen und sind von Untereinheiten nicht veränderbar
                throw DomainException.conflict("QUESTION_SCOPE", q.core()
                        ? "Der Kernfragebogen enthält nur Kernfragen."
                        : "Ein Zusatzfragebogen enthält nur Zusatzfragen der eigenen Einheit; Kernfragen sind automatisch enthalten und unveränderlich.");
            }
            if (question.status() == Status.ARCHIVED) {
                throw DomainException.conflict("QUESTION_ARCHIVED", "Archivierte Frage «" + question.key() + "» kann nicht aufgenommen werden.");
            }
            if (!questionIds.add(question.id())) {
                throw DomainException.invalid("DUPLICATE_QUESTION", "Frage «" + question.key() + "» ist mehrfach enthalten.");
            }
            boolean binding = !q.core() && Boolean.TRUE.equals(in.bindingForDescendants());
            items.add(new Item(v.id(), question.id(), pos++, binding));
        }
        repo.replaceItems(t(), draft.id(), items);
        audit.record(t(), actor(), "QNR_QUESTIONNAIRE_DRAFT_UPDATED", "questionnaire_version", draft.id(),
                map("questionnaireId", q.id().toString(), "items", items.size()));
        return questionnaire(q.ownerOrgUnitId());
    }

    @Transactional
    public QuestionnaireView publishQuestionnaire(UUID questionnaireId) {
        var q = loadQuestionnaireForEdit(questionnaireId);
        repo.lockQuestionnaire(t(), q.id());
        var draft = draftOf(q.id());
        var items = repo.items(t(), draft.id());
        List<Map<String, Object>> content = new ArrayList<>();
        for (Item it : items) {
            var v = repo.version(t(), it.questionVersionId()).orElseThrow();
            if (!v.published()) {
                var question = repo.question(t(), v.questionId()).orElseThrow();
                throw DomainException.conflict("QUESTION_NOT_PUBLISHED",
                        "Frage «" + question.key() + "» ist nur als Entwurf enthalten. Veröffentlichen Sie zuerst die Frage.");
            }
            content.add(map("questionVersionId", it.questionVersionId().toString(), "position", it.position(),
                    "binding", it.bindingForDescendants(), "contentHash", v.contentHash()));
        }
        String h = Sha256.hex(CanonicalJson.write(content));
        repo.publishQuestionnaireVersion(t(), draft.id(), h, authz.currentUser().id());
        audit.record(t(), actor(), "QNR_QUESTIONNAIRE_PUBLISHED", "questionnaire_version", draft.id(),
                map("questionnaireId", q.id().toString(), "items", items.size(), "contentHash", h));
        return questionnaire(q.ownerOrgUnitId());
    }

    /** Neuer Entwurf auf Basis der zuletzt veröffentlichten Version (veraltete Frageversionen bleiben, bis ersetzt). */
    @Transactional
    public QuestionnaireView newQuestionnaireVersion(UUID questionnaireId) {
        var q = loadQuestionnaireForEdit(questionnaireId);
        repo.lockQuestionnaire(t(), q.id());
        var versions = repo.questionnaireVersions(t(), q.id());
        if (versions.stream().anyMatch(v -> !v.published())) {
            throw DomainException.conflict("DRAFT_EXISTS", "Es besteht bereits ein Entwurf.");
        }
        var last = versions.get(versions.size() - 1);
        var v = new QuestionnaireVersion(UUID.randomUUID(), q.id(), last.versionNo() + 1, VersionStatus.DRAFT, null, null,
                authz.currentUser().id(), null, null);
        repo.insertQuestionnaireVersion(t(), v);
        repo.replaceItems(t(), v.id(), repo.items(t(), last.id()));
        audit.record(t(), actor(), "QNR_QUESTIONNAIRE_VERSION_CREATED", "questionnaire_version", v.id(),
                map("questionnaireId", q.id().toString(), "versionNo", v.versionNo()));
        return questionnaire(q.ownerOrgUnitId());
    }

    private Questionnaire loadQuestionnaireForEdit(UUID id) {
        var q = repo.questionnaire(t(), id).orElse(null);
        if (q == null) throw notFoundOrDenied("Fragebogen");
        requireEdit(q.ownerOrgUnitId());
        return q;
    }

    private QuestionnaireVersion draftOf(UUID questionnaireId) {
        return repo.questionnaireVersions(t(), questionnaireId).stream().filter(v -> !v.published()).findFirst()
                .orElseThrow(() -> DomainException.conflict("NO_DRAFT",
                        "Kein Entwurf vorhanden. Veröffentlichte Versionen sind unveränderlich – legen Sie eine neue Version an."));
    }

    // ===================== Vorschau =====================

    /**
     * {@code originOrgUnitName}: Name der Einheit, von der eine Frage vererbt wird – auch wenn die Person diese Einheit
     * sonst nicht lesen darf, denn die vererbte Frage ist Teil ihres Fragebogens (Transparenz der Herkunft, FB-07).
     */
    public record PreviewEntry(int number, EffectiveQuestionnaire.Origin origin, UUID originOrgUnitId,
                               String originOrgUnitName, Question question,
                               QuestionVersion version, Category category, boolean comparableWithEarlierVersions) {
    }

    public record Preview(UUID orgUnitId, LocalDate date, boolean drafts, List<PreviewEntry> entries, List<String> notes) {
    }

    /**
     * Effektiver Fragebogen einer OE (FB-02/03, Dok. 04 §2). {@code drafts=true} verwendet für Fragebogen, welche die
     * Person bearbeiten darf, den aktuellen Entwurf (sofern vorhanden) – nur zur Vorschau.
     */
    public Preview preview(UUID unitId, LocalDate date, boolean drafts) {
        requireRead(unitId);
        LocalDate d = date == null ? authz.today() : date;
        StructureSnapshot s = structure.snapshot(t(), d);
        if (!s.contains(unitId)) {
            throw DomainException.invalid("UNIT_NOT_IN_STRUCTURE", "Die Einheit besteht am Stichtag nicht.");
        }
        List<UUID> path = new ArrayList<>(s.ancestorsOrSelf(unitId));
        Collections.reverse(path);
        Map<UUID, Category> categories = new HashMap<>();
        repo.categories(t()).forEach(c -> categories.put(c.id(), c));
        List<String> notes = new ArrayList<>();

        List<EffectiveQuestionnaire.Source> core = sources(null, drafts, categories, notes);
        Map<UUID, List<EffectiveQuestionnaire.Source>> supplements = new HashMap<>();
        for (UUID u : path) {
            var src = sources(u, drafts, categories, notes);
            if (!src.isEmpty()) supplements.put(u, src);
        }
        var entries = EffectiveQuestionnaire.compose(core, path, supplements);
        Set<UUID> comparable = comparableVersionIds();
        Map<UUID, String> names = new HashMap<>();
        orgRepo.versionsAt(t(), d).forEach(v -> names.put(v.orgUnitId(), v.name()));
        List<PreviewEntry> result = new ArrayList<>();
        int n = 1;
        for (var e : entries) {
            var v = repo.version(t(), e.questionVersionId()).orElseThrow();
            var q = repo.question(t(), e.questionId()).orElseThrow();
            result.add(new PreviewEntry(n++, e.origin(), e.originOrgUnitId(),
                    e.originOrgUnitId() == null ? null : names.get(e.originOrgUnitId()), q, v, categories.get(v.content().categoryId()),
                    comparable.contains(v.id())));
        }
        if (result.size() > RECOMMENDED_MAX_QUESTIONS) {
            notes.add("Der effektive Fragebogen umfasst " + result.size() + " Fragen und überschreitet die empfohlene Länge von "
                    + RECOMMENDED_MAX_QUESTIONS + " (bei Kampagnen blockierend, Inkrement 2.2).");
        }
        if (core.isEmpty()) {
            notes.add("Es ist noch kein Kernfragebogen veröffentlicht.");
        }
        return new Preview(unitId, d, drafts, result, notes);
    }

    private List<EffectiveQuestionnaire.Source> sources(UUID owner, boolean drafts, Map<UUID, Category> categories,
                                                        List<String> notes) {
        var q = repo.questionnaireOf(t(), owner).orElse(null);
        if (q == null || q.status() != Status.ACTIVE) return List.of();
        var versions = repo.questionnaireVersions(t(), q.id());
        QuestionnaireVersion chosen = null;
        if (drafts && canEditOwner(owner)) {
            chosen = versions.stream().filter(v -> !v.published()).findFirst().orElse(null);
            if (chosen != null) notes.add("Vorschau enthält den Entwurf von «" + q.name() + "».");
        }
        if (chosen == null) {
            for (var v : versions) if (v.published()) chosen = v;
        }
        if (chosen == null) return List.of();
        List<EffectiveQuestionnaire.Source> out = new ArrayList<>();
        for (Item it : repo.items(t(), chosen.id())) {
            var v = repo.version(t(), it.questionVersionId()).orElseThrow();
            var cat = categories.get(v.content().categoryId());
            out.add(new EffectiveQuestionnaire.Source(it.questionVersionId(), it.questionId(), it.position(),
                    it.bindingForDescendants(), cat == null ? 0 : cat.sortOrder()));
        }
        return out;
    }

    /** Frageversionen, die durch eine genehmigte Erklärung mit einer früheren Version vergleichbar sind. */
    Set<UUID> comparableVersionIds() {
        Set<UUID> ids = new HashSet<>();
        for (var d : repo.declarations(t(), null)) {
            if ("APPROVED".equals(d.status())) ids.add(d.toVersionId());
        }
        return ids;
    }

    // ===================== Hilfen =====================

    private void requireActiveUnit(UUID owner) {
        if (owner == null) return;
        var node = authz.todaySnapshot().get(owner);
        if (node == null || !node.active()) {
            throw DomainException.invalid("UNIT_INVALID", "Die Organisationseinheit ist heute nicht aktiv.");
        }
    }

    /** Unbekannte Objekte: einheitliche Verweigerung für Personen ohne Kernrecht (keine Existenzauskunft). */
    private RuntimeException notFoundOrDenied(String what) {
        AuthorizationTracker.markChecked();
        if (canEditCore()) return DomainException.notFound(what);
        return new AccessDeniedProblem();
    }

    private static void requireLabel(Labels l) {
        if (l == null || l.de() == null || l.de().isBlank()) {
            throw DomainException.invalid("LABEL_REQUIRED", "Bezeichnung (Deutsch) ist erforderlich.");
        }
    }

    private static Labels trim(Labels l) {
        return new Labels(blank(l.de()), blank(l.fr()), blank(l.it()), blank(l.en()));
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String str(UUID u) {
        return u == null ? "KERN" : u.toString();
    }

    static Map<String, Object> map(Object... kv) {
        Map<String, Object> m = new HashMap<>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }
}
