package org.teampulse.iam;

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

import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

/**
 * Legt beim ersten Start die erste Organisationsadministration an (Henne-Ei-Problem der Rechtevergabe).
 * Wirkt nur für Bootstrap-Rollen (ORG_ADMIN, AUDITOR, USER_ADMIN), die niemand besitzt. Der Benutzer meldet sich danach über den
 * IdP an; die Bindung an (issuer, sub) erfolgt beim ersten Login.
 */
@Component
@Order(1)
public class BootstrapAdmin implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(BootstrapAdmin.class);

    private final IamRepository repo;
    private final TenantContext tenant;
    private final TeamPulseProperties props;
    private final AuditService audit;
    private final Clock clock;

    public BootstrapAdmin(IamRepository repo, TenantContext tenant, TeamPulseProperties props, AuditService audit,
                          Clock clock) {
        this.repo = repo;
        this.tenant = tenant;
        this.props = props;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        var b = props.bootstrap();
        if (b == null || b.adminUsername() == null || b.adminUsername().isBlank()) {
            return;
        }
        UUID t = tenant.tenantId();
        // Bootstrap-Rollen, die niemand (mehr) hält. Benutzeradministration ist seit E-30a eine eigene Rolle.
        var assignments = repo.listAssignments(t);
        java.util.List<String> missing = new java.util.ArrayList<>();
        for (String roleKey : new String[]{"ORG_ADMIN", "AUDITOR", "USER_ADMIN"}) {
            var role = repo.findRoleByKey(t, roleKey).orElse(null);
            if (role != null && assignments.stream().noneMatch(a -> a.roleId().equals(role.id()) && a.revokedAt() == null)) {
                missing.add(roleKey);
            }
        }
        if (missing.isEmpty()) {
            return;
        }
        String username = b.adminUsername().trim().toLowerCase();
        var user = repo.findUserByUsername(t, username).orElse(null);
        if (user == null) {
            // Identität gemäss Bindungsmodus vorab zuordnen (E-28; Vollständigkeit prüft BindingPolicy beim Start).
            repo.insertUserWithIdentity(t, UUID.randomUUID(), username,
                    b.adminDisplayName() == null ? username : b.adminDisplayName(),
                    b.adminEmail() == null || b.adminEmail().isBlank() ? null : b.adminEmail().trim(), null, null,
                    b.adminIssuer() == null || b.adminIssuer().isBlank() ? null : b.adminIssuer().trim(),
                    b.adminSubject() == null || b.adminSubject().isBlank() ? null : b.adminSubject().trim());
            user = repo.findUserByUsername(t, username).orElseThrow();
        }
        LocalDate today = LocalDate.now(clock);
        for (String roleKey : missing) {
            var role = repo.findRoleByKey(t, roleKey).orElseThrow();
            UUID id = UUID.randomUUID();
            repo.insertAssignment(t, new IamRepository.AssignmentRow(id, user.id(), role.id(), null, false, today,
                    null, null, "Bootstrap beim ersten Start", null, null, null));
            audit.record(t, Actor.system("bootstrap"), "ROLE_ASSIGNED", "role_assignment", id,
                    Map.of("username", username, "role", roleKey, "scope", "Mandant"));
        }
        LOG.info("Bootstrap: Organisationsadministration für '{}' angelegt.", username);
    }
}
