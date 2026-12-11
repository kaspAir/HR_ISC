package org.teampulse.org;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/org")
public class OrgController {

    private final OrgService org;

    public OrgController(OrgService org) {
        this.org = org;
    }

    // ---- DTOs ----

    public record TypeDto(UUID id, String key, String labelDe, String labelFr, String labelIt, String labelEn,
                          Boolean maySurveyUnit, Integer sortOrder, Boolean active) {
        static TypeDto of(OrgRepository.TypeRow r) {
            return new TypeDto(r.id(), r.key(), r.labelDe(), r.labelFr(), r.labelIt(), r.labelEn(),
                    r.maySurveyUnit(), r.sortOrder(), r.active());
        }

        OrgRepository.TypeRow toRow() {
            return new OrgRepository.TypeRow(id, key, labelDe, labelFr, labelIt, labelEn,
                    Boolean.TRUE.equals(maySurveyUnit), sortOrder == null ? 0 : sortOrder, !Boolean.FALSE.equals(active));
        }
    }

    public record UnitDto(UUID id, UUID versionId, UUID parentId, UUID typeId, String name, String externalRef,
                          String sizeBand, String status, LocalDate validFrom, LocalDate validTo, String changeKind,
                          String changeReason, boolean canEdit) {
        static UnitDto of(OrgRepository.VersionRow v, boolean canEdit) {
            return new UnitDto(v.orgUnitId(), v.versionId(), v.parentId(), v.typeId(), v.name(), v.externalRef(),
                    v.sizeBand(), v.status(), v.validFrom(), v.validTo(), v.changeKind(), v.changeReason(), canEdit);
        }
    }

    public record UnitRequest(UUID parentId, @NotNull UUID typeId, @NotBlank @Size(max = 200) String name,
                              @Size(max = 100) String externalRef, String sizeBand, LocalDate effectiveDate,
                              @Size(max = 500) String reason) {
        OrgService.UnitInput toInput() {
            return new OrgService.UnitInput(parentId, typeId, name, externalRef, sizeBand, effectiveDate, reason);
        }
    }

    public record MoveRequest(UUID newParentId, LocalDate effectiveDate, @Size(max = 500) String reason) {
    }

    public record ArchiveRequest(LocalDate effectiveDate, @Size(max = 500) String reason) {
    }

    // ---- Typen ----

    @GetMapping("/types")
    public List<TypeDto> types() {
        return org.listTypes().stream().map(TypeDto::of).toList();
    }

    @PostMapping("/types")
    @ResponseStatus(HttpStatus.CREATED)
    public TypeDto createType(@Valid @RequestBody TypeDto t) {
        return TypeDto.of(org.createType(t.toRow()));
    }

    @PutMapping("/types/{id}")
    public TypeDto updateType(@PathVariable UUID id, @Valid @RequestBody TypeDto t) {
        return TypeDto.of(org.updateType(id, t.toRow()));
    }

    // ---- Einheiten ----

    @GetMapping("/units")
    public List<UnitDto> units(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return org.structureAt(date).stream()
                .map(u -> UnitDto.of(u.version(), u.canEdit())).toList();
    }

    @GetMapping("/units/{id}/history")
    public List<UnitDto> history(@PathVariable UUID id) {
        return org.history(id).stream().map(v -> UnitDto.of(v, false)).toList();
    }

    @PostMapping("/units")
    @ResponseStatus(HttpStatus.CREATED)
    public UnitDto create(@Valid @RequestBody UnitRequest r) {
        return UnitDto.of(org.create(r.toInput()), true);
    }

    @PutMapping("/units/{id}")
    public UnitDto update(@PathVariable UUID id, @Valid @RequestBody UnitRequest r) {
        return UnitDto.of(org.update(id, r.toInput()), true);
    }

    @PostMapping("/units/{id}/move")
    public UnitDto move(@PathVariable UUID id, @Valid @RequestBody MoveRequest r) {
        return UnitDto.of(org.move(id, r.newParentId(), r.effectiveDate(), r.reason()), true);
    }

    @PostMapping("/units/{id}/archive")
    public UnitDto archive(@PathVariable UUID id, @Valid @RequestBody ArchiveRequest r) {
        return UnitDto.of(org.archive(id, r.effectiveDate(), r.reason()), true);
    }
}
