package org.teampulse.iam;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Angaben zur angemeldeten Person und ihren wirksamen Rechten (für die Oberfläche). */
@RestController
public class MeController {

    private final AuthorizationService authz;

    public MeController(AuthorizationService authz) {
        this.authz = authz;
    }

    public record GrantDto(UUID assignmentId, String roleKey, List<String> permissions, UUID orgUnitId,
                           boolean includeDescendants, LocalDate validFrom, LocalDate validTo, boolean activeToday) {
    }

    public record MeDto(UUID id, String username, String displayName, List<GrantDto> grants) {
    }

    @GetMapping("/api/me")
    public MeDto me() {
        authz.authenticatedOnly();
        CurrentUser u = authz.currentUser();
        LocalDate today = authz.today();
        var grants = authz.currentGrants().stream()
                .filter(g -> !g.expiredOn(today))
                .map(g -> new GrantDto(g.assignmentId(), g.roleKey(),
                        g.permissions().stream().map(Enum::name).sorted().toList(), g.orgUnitId(),
                        g.includeDescendants(), g.validFrom(), g.validTo(), g.validOn(today)))
                .toList();
        return new MeDto(u.id(), u.username(), u.displayName(), grants);
    }
}
