package org.teampulse.questionnaire;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.DomainException;
import org.teampulse.common.TenantContext;
import org.teampulse.iam.AuthorizationService;
import org.teampulse.iam.CurrentUser;
import org.teampulse.questionnaire.QnrModel.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Vergleichbarkeitserklärungen (E-11, FB-05): Geänderte Frageversionen sind nie automatisch vergleichbar. Eine Erklärung
 * wird beantragt und von einer ANDEREN berechtigten Person genehmigt oder abgelehnt (Vier-Augen-Prinzip, im Dienst und
 * per DB-Check erzwungen). Skalen- oder Polaritätswechsel sind nie erklärbar vergleichbar.
 */
@Service
public class ComparabilityService {

    private final QuestionnaireRepository repo;
    private final QuestionnaireService qnr;
    private final AuthorizationService authz;
    private final AuditService audit;
    private final TenantContext tenant;

    public ComparabilityService(QuestionnaireRepository repo, QuestionnaireService qnr, AuthorizationService authz,
                                AuditService audit, TenantContext tenant) {
        this.repo = repo;
        this.qnr = qnr;
        this.authz = authz;
        this.audit = audit;
        this.tenant = tenant;
    }

    private UUID t() {
        return tenant.tenantId();
    }

    private Actor actor() {
        CurrentUser u = authz.currentUser();
        return new Actor(u.id(), u.username());
    }

    /** Erklärungen zu einer Frage (oder alle lesbaren, wenn {@code questionId == null}). */
    public List<Declaration> list(UUID questionId) {
        if (questionId != null) {
            var q = qnr.question(questionId).question(); // prüft Leserecht
            return repo.declarations(t(), q.id());
        }
        qnr.requireRead(null);
        Map<UUID, Question> questions = new HashMap<>();
        repo.questions(t()).forEach(q -> questions.put(q.id(), q));
        return repo.declarations(t(), null).stream()
                .filter(d -> qnr.canReadOwner(questions.get(d.questionId()).ownerOrgUnitId()))
                .toList();
    }

    @Transactional
    public Declaration request(UUID fromVersionId, UUID toVersionId, String reason) {
        var from = repo.version(t(), fromVersionId).orElseThrow(() -> DomainException.invalid("VERSION_INVALID", "Unbekannte Version."));
        var to = repo.version(t(), toVersionId).orElseThrow(() -> DomainException.invalid("VERSION_INVALID", "Unbekannte Version."));
        var q = repo.question(t(), from.questionId()).orElseThrow();
        qnr.requireEdit(q.ownerOrgUnitId());
        if (!from.questionId().equals(to.questionId())) {
            throw DomainException.invalid("DIFFERENT_QUESTIONS", "Vergleichbarkeit nur zwischen Versionen derselben Frage.");
        }
        if (!from.published() || !to.published()) {
            throw DomainException.conflict("NOT_PUBLISHED", "Nur veröffentlichte Versionen können verglichen werden.");
        }
        if (from.versionNo() >= to.versionNo()) {
            throw DomainException.invalid("ORDER", "Die frühere Version muss vor der neueren liegen.");
        }
        if (!from.scale().equals(to.scale()) || from.content().polarity() != to.content().polarity()
                || from.content().allowNotApplicable() != to.content().allowNotApplicable()) {
            throw DomainException.conflict("NOT_DECLARABLE",
                    "Skalen-, Polaritäts- oder Antwortoptionswechsel sind nie als vergleichbar erklärbar (Dok. 04 §3).");
        }
        if (reason == null || reason.trim().length() < 5) {
            throw DomainException.invalid("REASON_REQUIRED", "Eine fachliche Begründung (mind. 5 Zeichen) ist erforderlich.");
        }
        boolean open = repo.declarations(t(), q.id()).stream().anyMatch(d -> d.fromVersionId().equals(fromVersionId)
                && d.toVersionId().equals(toVersionId) && !"REJECTED".equals(d.status()));
        if (open) {
            throw DomainException.conflict("ALREADY_DECLARED", "Für dieses Versionspaar besteht bereits ein Antrag oder eine Erklärung.");
        }
        var d = new Declaration(UUID.randomUUID(), q.id(), fromVersionId, toVersionId, reason.trim(), "REQUESTED",
                authz.currentUser().id(), null, null, null, null);
        repo.insertDeclaration(t(), d);
        audit.record(t(), actor(), "QNR_COMPARABILITY_REQUESTED", "comparability_declaration", d.id(),
                QuestionnaireService.map("questionKey", q.key(), "fromVersion", from.versionNo(), "toVersion", to.versionNo()));
        return repo.declarationForUpdate(t(), d.id()).orElseThrow();
    }

    @Transactional
    public Declaration decide(UUID declarationId, boolean approve, String note) {
        var d = repo.declarationForUpdate(t(), declarationId).orElse(null);
        if (d == null) {
            qnr.requireRead(null);
            throw DomainException.notFound("Erklärung");
        }
        var q = repo.question(t(), d.questionId()).orElseThrow();
        qnr.requireEdit(q.ownerOrgUnitId());
        if (!"REQUESTED".equals(d.status())) {
            throw DomainException.conflict("ALREADY_DECIDED", "Die Erklärung ist bereits entschieden.");
        }
        if (d.requestedBy().equals(authz.currentUser().id())) {
            throw DomainException.conflict("FOUR_EYES",
                    "Vier-Augen-Prinzip: Die beantragende Person kann die Erklärung nicht selbst entscheiden.");
        }
        repo.decide(t(), declarationId, approve ? "APPROVED" : "REJECTED", authz.currentUser().id(),
                note == null || note.isBlank() ? null : note.trim());
        audit.record(t(), actor(), approve ? "QNR_COMPARABILITY_APPROVED" : "QNR_COMPARABILITY_REJECTED",
                "comparability_declaration", declarationId,
                QuestionnaireService.map("questionKey", q.key(), "requestedBy", d.requestedBy().toString()));
        return repo.declarationForUpdate(t(), declarationId).orElseThrow();
    }

    /** Vergleichbarkeitsfamilien einer Frage: Versionen, die über genehmigte Erklärungen verbunden sind. */
    public List<Set<Integer>> families(UUID questionId) {
        var view = qnr.question(questionId);
        Map<UUID, Integer> no = new HashMap<>();
        view.versions().forEach(v -> no.put(v.id(), v.versionNo()));
        Map<UUID, UUID> parent = new HashMap<>();
        view.versions().forEach(v -> parent.put(v.id(), v.id()));
        for (var d : repo.declarations(t(), questionId)) {
            if ("APPROVED".equals(d.status())) {
                parent.put(find(parent, d.toVersionId()), find(parent, d.fromVersionId()));
            }
        }
        Map<UUID, Set<Integer>> groups = new HashMap<>();
        for (UUID v : parent.keySet()) {
            groups.computeIfAbsent(find(parent, v), k -> new java.util.TreeSet<>()).add(no.get(v));
        }
        return groups.values().stream().filter(s -> s.size() > 1).toList();
    }

    private static UUID find(Map<UUID, UUID> parent, UUID x) {
        while (!parent.get(x).equals(x)) x = parent.get(x);
        return x;
    }
}
