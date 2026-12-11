package org.teampulse.questionnaire;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.teampulse.common.DomainException;
import org.teampulse.questionnaire.QnrModel.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Fragebogenmanagement (Inkrement 2.1). {@code owner=core} bezeichnet den Kern, sonst die ID einer OE. */
@RestController
@RequestMapping("/api/qnr")
public class QuestionnaireController {

    private final QuestionnaireService qnr;
    private final ComparabilityService comparability;

    public QuestionnaireController(QuestionnaireService qnr, ComparabilityService comparability) {
        this.qnr = qnr;
        this.comparability = comparability;
    }

    static UUID owner(String owner) {
        if (owner == null || owner.isBlank() || owner.equalsIgnoreCase("core")) return null;
        try {
            return UUID.fromString(owner);
        } catch (IllegalArgumentException e) {
            throw DomainException.invalid("OWNER_INVALID", "owner muss «core» oder die ID einer Organisationseinheit sein.");
        }
    }

    // ---------------- DTOs ----------------

    public record LabelsDto(@Size(max = 500) String de, @Size(max = 500) String fr, @Size(max = 500) String it,
                            @Size(max = 500) String en) {
        Labels toLabels() {
            return new Labels(de, fr, it, en);
        }

        static LabelsDto of(Labels l) {
            return l == null ? null : new LabelsDto(l.de(), l.fr(), l.it(), l.en());
        }
    }

    public record CategoryDto(UUID id, UUID ownerOrgUnitId, String key, LabelsDto labels, int sortOrder, String status) {
        static CategoryDto of(Category c) {
            return c == null ? null : new CategoryDto(c.id(), c.ownerOrgUnitId(), c.key(), LabelsDto.of(c.labels()),
                    c.sortOrder(), c.status().name());
        }
    }

    public record CategoryRequest(String owner, @Size(max = 40) String key, @Valid LabelsDto labels, Integer sortOrder,
                                  Boolean archived) {
    }

    public record ContentDto(@Valid LabelsDto text, @Valid LabelsDto help, UUID categoryId, Polarity polarity,
                             Boolean allowNotApplicable) {
        QuestionContent toContent() {
            return new QuestionContent(text == null ? null : text.toLabels(), help == null ? null : help.toLabels(),
                    categoryId, polarity, allowNotApplicable == null || allowNotApplicable);
        }
    }

    public record VersionDto(UUID id, int versionNo, String status, LabelsDto text, LabelsDto help, UUID categoryId,
                             String polarity, boolean allowNotApplicable, String scale, String contentHash,
                             Instant createdAt, Instant publishedAt) {
        static VersionDto of(QuestionVersion v) {
            var c = v.content();
            return new VersionDto(v.id(), v.versionNo(), v.status().name(), LabelsDto.of(c.text()), LabelsDto.of(c.help()),
                    c.categoryId(), c.polarity().name(), c.allowNotApplicable(), v.scale(), v.contentHash(),
                    v.createdAt(), v.publishedAt());
        }
    }

    public record QuestionDto(UUID id, String key, UUID ownerOrgUnitId, String status, List<VersionDto> versions) {
        static QuestionDto of(QuestionnaireService.QuestionView v) {
            return new QuestionDto(v.question().id(), v.question().key(), v.question().ownerOrgUnitId(),
                    v.question().status().name(), v.versions().stream().map(VersionDto::of).toList());
        }
    }

    public record CreateQuestionRequest(String owner, @Size(max = 60) String key, @Valid ContentDto content) {
    }

    public record ItemDto(UUID questionVersionId, UUID questionId, int position, boolean bindingForDescendants) {
    }

    public record QuestionnaireVersionDto(UUID id, int versionNo, String status, String contentHash, Instant createdAt,
                                          Instant publishedAt, List<ItemDto> items) {
    }

    public record QuestionnaireDto(UUID id, UUID ownerOrgUnitId, String kind, String name, String status,
                                   List<QuestionnaireVersionDto> versions) {
        static QuestionnaireDto of(QuestionnaireService.QuestionnaireView v) {
            if (v.questionnaire() == null) return null;
            var q = v.questionnaire();
            return new QuestionnaireDto(q.id(), q.ownerOrgUnitId(), q.kind(), q.name(), q.status().name(),
                    v.versions().stream().map(x -> new QuestionnaireVersionDto(x.id(), x.versionNo(), x.status().name(),
                            x.contentHash(), x.createdAt(), x.publishedAt(), v.items().get(x.id()).stream()
                            .map(i -> new ItemDto(i.questionVersionId(), i.questionId(), i.position(), i.bindingForDescendants()))
                            .toList())).toList());
        }
    }

    public record CreateQuestionnaireRequest(String owner, @Size(max = 200) String name) {
    }

    public record DraftItemsRequest(List<QuestionnaireService.ItemInput> items) {
    }

    public record DeclarationRequest(@NotNull UUID fromVersionId, @NotNull UUID toVersionId, @Size(max = 1000) String reason) {
    }

    public record DecisionRequest(@Size(max = 1000) String note) {
    }

    public record PreviewEntryDto(int number, String origin, UUID originOrgUnitId, String originOrgUnitName, UUID questionId, String questionKey,
                                  UUID versionId, int versionNo, String versionStatus, LabelsDto text, LabelsDto help,
                                  CategoryDto category, String polarity, boolean allowNotApplicable, String scale,
                                  boolean comparableWithEarlierVersions) {
    }

    public record PreviewDto(UUID orgUnitId, LocalDate date, boolean drafts, List<PreviewEntryDto> entries, List<String> notes,
                             Map<String, Object> scale) {
    }

    // ---------------- Bereich ----------------

    @GetMapping("/scope")
    public QuestionnaireService.Scope scope() {
        return qnr.scope();
    }

    // ---------------- Kategorien ----------------

    @GetMapping("/categories")
    public List<CategoryDto> categories(@RequestParam(defaultValue = "core") String owner,
                                        @RequestParam(defaultValue = "false") boolean includeInherited) {
        return qnr.categories(owner(owner), includeInherited).stream().map(CategoryDto::of).toList();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryDto createCategory(@Valid @RequestBody CategoryRequest r) {
        return CategoryDto.of(qnr.createCategory(owner(r.owner()), r.key(), r.labels() == null ? null : r.labels().toLabels(),
                r.sortOrder() == null ? 0 : r.sortOrder()));
    }

    @PutMapping("/categories/{id}")
    public CategoryDto updateCategory(@PathVariable UUID id, @Valid @RequestBody CategoryRequest r) {
        return CategoryDto.of(qnr.updateCategory(id, r.labels() == null ? null : r.labels().toLabels(), r.sortOrder(), r.archived()));
    }

    // ---------------- Fragen ----------------

    @GetMapping("/questions")
    public List<QuestionDto> questions(@RequestParam(defaultValue = "core") String owner) {
        return qnr.questions(owner(owner)).stream().map(QuestionDto::of).toList();
    }

    @GetMapping("/questions/{id}")
    public QuestionDto question(@PathVariable UUID id) {
        return QuestionDto.of(qnr.question(id));
    }

    @PostMapping("/questions")
    @ResponseStatus(HttpStatus.CREATED)
    public QuestionDto createQuestion(@Valid @RequestBody CreateQuestionRequest r) {
        return QuestionDto.of(qnr.createQuestion(owner(r.owner()), r.key(), r.content() == null ? null : r.content().toContent()));
    }

    @PutMapping("/questions/{id}/draft")
    public QuestionDto updateDraft(@PathVariable UUID id, @Valid @RequestBody ContentDto c) {
        return QuestionDto.of(qnr.updateDraft(id, c.toContent()));
    }

    @PostMapping("/questions/{id}/publish")
    public QuestionDto publish(@PathVariable UUID id) {
        return QuestionDto.of(qnr.publish(id));
    }

    @PostMapping("/questions/{id}/new-version")
    public QuestionDto newVersion(@PathVariable UUID id) {
        return QuestionDto.of(qnr.newVersion(id));
    }

    @PostMapping("/questions/{id}/discard-draft")
    public QuestionDto discardDraft(@PathVariable UUID id) {
        return QuestionDto.of(qnr.discardDraft(id));
    }

    @PostMapping("/questions/{id}/archive")
    public QuestionDto archive(@PathVariable UUID id) {
        return QuestionDto.of(qnr.setArchived(id, true));
    }

    @PostMapping("/questions/{id}/reactivate")
    public QuestionDto reactivate(@PathVariable UUID id) {
        return QuestionDto.of(qnr.setArchived(id, false));
    }

    // ---------------- Fragebogen ----------------

    @GetMapping("/questionnaires")
    public QuestionnaireDto questionnaire(@RequestParam(defaultValue = "core") String owner) {
        return QuestionnaireDto.of(qnr.questionnaire(owner(owner)));
    }

    @PostMapping("/questionnaires")
    @ResponseStatus(HttpStatus.CREATED)
    public QuestionnaireDto createQuestionnaire(@Valid @RequestBody CreateQuestionnaireRequest r) {
        return QuestionnaireDto.of(qnr.createQuestionnaire(owner(r.owner()), r.name()));
    }

    @PutMapping("/questionnaires/{id}/draft")
    public QuestionnaireDto updateQuestionnaireDraft(@PathVariable UUID id, @RequestBody DraftItemsRequest r) {
        return QuestionnaireDto.of(qnr.updateQuestionnaireDraft(id, r.items()));
    }

    @PostMapping("/questionnaires/{id}/publish")
    public QuestionnaireDto publishQuestionnaire(@PathVariable UUID id) {
        return QuestionnaireDto.of(qnr.publishQuestionnaire(id));
    }

    @PostMapping("/questionnaires/{id}/new-version")
    public QuestionnaireDto newQuestionnaireVersion(@PathVariable UUID id) {
        return QuestionnaireDto.of(qnr.newQuestionnaireVersion(id));
    }

    // ---------------- Vorschau ----------------

    @GetMapping("/preview")
    public PreviewDto preview(@RequestParam UUID unitId,
                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                              @RequestParam(defaultValue = "false") boolean drafts) {
        var p = qnr.preview(unitId, date, drafts);
        var entries = p.entries().stream().map(e -> new PreviewEntryDto(e.number(), e.origin().name(), e.originOrgUnitId(),
                e.originOrgUnitName(),
                e.question().id(), e.question().key(), e.version().id(), e.version().versionNo(), e.version().status().name(),
                LabelsDto.of(e.version().content().text()), LabelsDto.of(e.version().content().help()),
                CategoryDto.of(e.category()), e.version().content().polarity().name(),
                e.version().content().allowNotApplicable(), e.version().scale(), e.comparableWithEarlierVersions())).toList();
        Map<String, Object> scale = Map.of(
                "key", QnrModel.SCALE_AGREEMENT_1_5,
                "values", List.of(Map.of("value", 1, "labelDe", "trifft gar nicht zu"), Map.of("value", 2, "labelDe", "trifft eher nicht zu"),
                        Map.of("value", 3, "labelDe", "teils-teils"), Map.of("value", 4, "labelDe", "trifft eher zu"),
                        Map.of("value", 5, "labelDe", "trifft voll zu")),
                "notApplicableLabelDe", "Nicht beurteilbar",
                "unansweredAllowed", true);
        return new PreviewDto(p.orgUnitId(), p.date(), p.drafts(), entries, p.notes(), scale);
    }

    // ---------------- Vergleichbarkeit ----------------

    @GetMapping("/comparability")
    public List<Declaration> declarations(@RequestParam(required = false) UUID questionId) {
        return comparability.list(questionId);
    }

    @GetMapping("/questions/{id}/comparability-families")
    public List<Set<Integer>> families(@PathVariable UUID id) {
        return comparability.families(id);
    }

    @PostMapping("/comparability")
    @ResponseStatus(HttpStatus.CREATED)
    public Declaration request(@Valid @RequestBody DeclarationRequest r) {
        return comparability.request(r.fromVersionId(), r.toVersionId(), r.reason());
    }

    @PostMapping("/comparability/{id}/approve")
    public Declaration approve(@PathVariable UUID id, @Valid @RequestBody(required = false) DecisionRequest r) {
        return comparability.decide(id, true, r == null ? null : r.note());
    }

    @PostMapping("/comparability/{id}/reject")
    public Declaration reject(@PathVariable UUID id, @Valid @RequestBody(required = false) DecisionRequest r) {
        return comparability.decide(id, false, r == null ? null : r.note());
    }
}
