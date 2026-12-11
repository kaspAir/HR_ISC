package org.teampulse.iam;

import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.AccessDeniedProblem;
import org.teampulse.common.TenantContext;

import java.util.Map;

/**
 * Ordnet ein OIDC-Token einem TeamPulse-Konto zu. Konten werden nicht automatisch angelegt:
 * Nur vorab erfasste administrative Benutzer erhalten Zugang (E-28). Die Bindung an
 * (issuer, sub) erfolgt beim ersten Login und ist danach unveränderlich.
 */
@Service
public class UserResolver {

    private final IamRepository repo;
    private final TenantContext tenant;
    private final AuditService audit;

    public UserResolver(IamRepository repo, TenantContext tenant, AuditService audit) {
        this.repo = repo;
        this.tenant = tenant;
        this.audit = audit;
    }

    @Transactional
    public CurrentUser resolve(Jwt jwt) {
        String issuer = jwt.getIssuer() == null ? "" : jwt.getIssuer().toString();
        String subject = jwt.getSubject();
        var t = tenant.tenantId();
        var row = repo.findUserBySubject(t, issuer, subject).orElse(null);
        if (row == null) {
            String username = jwt.getClaimAsString("preferred_username");
            if (username == null) {
                throw new AccessDeniedProblem();
            }
            row = repo.findUserByUsername(t, username).orElseThrow(AccessDeniedProblem::new);
            if (row.subject() != null) {
                // Benutzername gehört bereits zu einer anderen Identität – keine Übernahme.
                throw new AccessDeniedProblem();
            }
            if (repo.linkUser(t, row.id(), issuer, subject) != 1) {
                throw new AccessDeniedProblem();
            }
            audit.record(t, new Actor(row.id(), row.username()), "USER_LINKED", "user_account", row.id(),
                    Map.of("issuer", issuer, "subject", subject));
        }
        if (!"ACTIVE".equals(row.status())) {
            throw new AccessDeniedProblem();
        }
        return new CurrentUser(row.id(), row.username(), row.displayName());
    }
}
