package org.teampulse.iam;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/iam")
public class IamController {

    private final IamService iam;
    private final AuthorizationService authz;

    public IamController(IamService iam, AuthorizationService authz) {
        this.iam = iam;
        this.authz = authz;
    }

    // ---- DTOs ----
    public record PermissionDto(String key, String domain, String description) {
    }

    /**
     * E-Mail und Identitätsangaben nur für die mandantenweite Benutzeradministration (E-30).
     * {@code manageable}: Anzeigename änderbar; {@code administrable}: Status, E-Mail, Identität änderbar.
     */
    public record UserDto(UUID id, String username, String displayName, String email, String status, boolean linked,
                          boolean manageable, boolean administrable, String issuer) {
        static UserDto of(IamService.UserView v) {
            var r = v.row();
            return new UserDto(r.id(), r.username(), r.displayName(), v.administrable() ? r.email() : null, r.status(),
                    r.subject() != null, v.manageable(), v.administrable(), v.administrable() ? r.issuer() : null);
        }
    }

    public record CreateUserRequest(@NotBlank @Size(max = 63) String username,
                                    @NotBlank @Size(max = 200) String displayName,
                                    @Size(max = 200) String email, @Size(max = 500) String issuer,
                                    @Size(max = 255) String subject) {
    }

    /** {@code null} = unverändert. */
    public record UpdateUserRequest(@Size(max = 200) String displayName, @Size(max = 200) String email,
                                    String status, @Size(max = 500) String issuer, @Size(max = 255) String subject) {
    }

    public record RoleDto(UUID id, String key, String name, String description, boolean template,
                          List<String> permissions) {
        static RoleDto of(IamRepository.RoleRow r) {
            return new RoleDto(r.id(), r.key(), r.name(), r.description(), r.template(),
                    r.permissions().stream().map(Enum::name).sorted().toList());
        }
    }

    public record RoleRequest(@Size(max = 40) String key, @Size(max = 200) String name,
                              @Size(max = 1000) String description, Set<Permission> permissions) {
    }

    public record AssignmentDto(UUID id, UUID userId, UUID roleId, UUID orgUnitId, boolean includeDescendants,
                                LocalDate validFrom, LocalDate validTo, UUID grantedBy, String note, boolean revoked) {
        static AssignmentDto of(IamRepository.AssignmentRow a) {
            return new AssignmentDto(a.id(), a.userId(), a.roleId(), a.orgUnitId(), a.includeDescendants(),
                    a.validFrom(), a.validTo(), a.grantedBy(), a.note(), a.revokedAt() != null);
        }
    }

    public record AssignRequest(@NotNull UUID userId, @NotNull UUID roleId, UUID orgUnitId,
                                Boolean includeDescendants, LocalDate validFrom, LocalDate validTo,
                                @Size(max = 500) String note) {
    }

    // ---- Endpunkte ----

    @GetMapping("/permissions")
    public List<PermissionDto> permissions() {
        authz.requireAnywhere(Permission.IAM_ASSIGN);
        return Arrays.stream(Permission.values())
                .map(p -> new PermissionDto(p.name(), p.domain(), p.description())).toList();
    }

    @GetMapping("/users")
    public List<UserDto> users() {
        return iam.listUsers().stream().map(UserDto::of).toList();
    }

    /** N-7: exakte Suche, Minimalantwort (id, username, displayName). */
    @GetMapping("/users/lookup")
    public IamService.LookupResult lookupUser(@RequestParam String username) {
        return iam.lookupUser(username).orElseThrow(() -> org.teampulse.common.DomainException.notFound("Benutzer"));
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public UserDto createUser(@Valid @RequestBody CreateUserRequest r) {
        return UserDto.of(iam.createUser(r.username(), r.displayName(), r.email(), r.issuer(), r.subject()));
    }

    @PutMapping("/users/{id}")
    public UserDto updateUser(@PathVariable UUID id, @Valid @RequestBody UpdateUserRequest r) {
        return UserDto.of(iam.updateUser(id, r.displayName(), r.email(), r.status(), r.issuer(), r.subject()));
    }

    @GetMapping("/roles")
    public List<RoleDto> roles() {
        return iam.listRoles().stream().map(RoleDto::of).toList();
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public RoleDto createRole(@Valid @RequestBody RoleRequest r) {
        return RoleDto.of(iam.createRole(r.key(), r.name(), r.description(), r.permissions()));
    }

    @PutMapping("/roles/{id}")
    public RoleDto updateRole(@PathVariable UUID id, @Valid @RequestBody RoleRequest r) {
        return RoleDto.of(iam.updateRole(id, r.name(), r.description(), r.permissions()));
    }

    @GetMapping("/assignments")
    public List<AssignmentDto> assignments(@RequestParam(required = false) UUID userId) {
        return iam.listAssignments(userId).stream().map(AssignmentDto::of).toList();
    }

    @PostMapping("/assignments")
    @ResponseStatus(HttpStatus.CREATED)
    public AssignmentDto assign(@Valid @RequestBody AssignRequest r) {
        return AssignmentDto.of(iam.assign(r.userId(), r.roleId(), r.orgUnitId(), Boolean.TRUE.equals(r.includeDescendants()),
                r.validFrom(), r.validTo(), r.note()));
    }

    @PostMapping("/assignments/{id}/revoke")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable UUID id) {
        iam.revoke(id);
    }

    @GetMapping("/sod-report")
    public List<IamService.UserSod> sodReport() {
        return iam.sodReport();
    }
}
