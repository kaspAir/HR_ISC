package org.teampulse.iam;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.teampulse.audit.Actor;
import org.teampulse.audit.AuditService;
import org.teampulse.common.AccessDeniedProblem;
import org.teampulse.common.TenantContext;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

/**
 * Ordnet ein (bereits auf Signatur, Aussteller und Zielgruppe geprüftes) OIDC-Token einem TeamPulse-Konto zu.
 *
 * <p>Konten werden nicht automatisch angelegt (E-28). Für die <b>Erstbindung</b> eines vorab erfassten Kontos
 * an (issuer, sub) gilt der Bindungsmodus (E-28: SUBJECT – keine Erstbindung, Identität vorab zugeordnet;
 * VERIFIED_EMAIL – E-Mail Pflicht, Aussteller vertrauenswürdig; USERNAME_DEV – nur Entwicklung) und kumulativ (B-002):
 * <ol>
 *   <li>Das Konto ist noch nicht gebunden (eine Bindung ist danach unveränderlich).</li>
 *   <li>Das Konto ist aktiv – deaktivierte Konten werden nicht gebunden.</li>
 *   <li>Die Bindungsfrist ist nicht abgelaufen.</li>
 *   <li>Ist beim Konto eine E-Mail-Adresse erfasst, muss das Token dieselbe, vom IdP verifizierte Adresse tragen.</li>
 *   <li>Die Bindung erfolgt atomar (bedingtes UPDATE); bei gleichzeitigen Erstanmeldungen gewinnt genau eine.</li>
 * </ol>
 * Fehlgeschlagene Bindungsversuche werden ohne Token-Inhalte geloggt.
 */
@Service
public class UserResolver {

    private static final Logger LOG = LoggerFactory.getLogger(UserResolver.class);

    private final IamRepository repo;
    private final TenantContext tenant;
    private final AuditService audit;
    private final Clock clock;
    private final BindingPolicy policy;

    public UserResolver(IamRepository repo, TenantContext tenant, AuditService audit, Clock clock, BindingPolicy policy) {
        this.repo = repo;
        this.tenant = tenant;
        this.audit = audit;
        this.clock = clock;
        this.policy = policy;
    }

    @Transactional
    public CurrentUser resolve(Jwt jwt) {
        String issuer = jwt.getIssuer() == null ? "" : jwt.getIssuer().toString();
        String subject = jwt.getSubject();
        var t = tenant.tenantId();
        var row = repo.findUserBySubject(t, issuer, subject).orElse(null);
        if (row == null) {
            row = bindFirstLogin(jwt, issuer, subject);
        }
        if (!"ACTIVE".equals(row.status())) {
            throw new AccessDeniedProblem();
        }
        return new CurrentUser(row.id(), row.username(), row.displayName());
    }

    private IamRepository.UserRow bindFirstLogin(Jwt jwt, String issuer, String subject) {
        var t = tenant.tenantId();
        // E-28: Im Modus SUBJECT gibt es keine Erstbindung – die Identität ist vorab zugeordnet (Suche oben).
        if (policy.mode() == org.teampulse.common.TeamPulseProperties.BindingMode.SUBJECT) {
            throw denied("Modus SUBJECT: keine vorab zugeordnete Identität", null);
        }
        String username = jwt.getClaimAsString("preferred_username");
        if (username == null || subject == null) {
            throw denied("kein Benutzername/Subjekt im Token", null);
        }
        var row = repo.findUserByUsername(t, username.trim().toLowerCase()).orElseThrow(() -> denied("kein Konto", null));
        if (row.subject() != null) {
            throw denied("Konto bereits an andere Identität gebunden", row.username());
        }
        if (!"ACTIVE".equals(row.status())) {
            throw denied("Konto deaktiviert", row.username());
        }
        if (row.linkExpiresAt() != null && !row.linkExpiresAt().isAfter(Instant.now(clock))) {
            throw denied("Bindungsfrist abgelaufen", row.username());
        }
        if (policy.mode() == org.teampulse.common.TeamPulseProperties.BindingMode.VERIFIED_EMAIL) {
            if (row.email() == null) {
                throw denied("Modus VERIFIED_EMAIL: keine vorab erfasste E-Mail", row.username());
            }
            if (!policy.isTrustedIssuer(issuer)) {
                throw denied("Modus VERIFIED_EMAIL: Aussteller nicht vertrauenswürdig", row.username());
            }
        }
        if (row.email() != null) {
            String email = jwt.getClaimAsString("email");
            Boolean verified = jwt.getClaimAsBoolean("email_verified");
            if (email == null || !Boolean.TRUE.equals(verified) || !row.email().equalsIgnoreCase(email.trim())) {
                throw denied("E-Mail nicht verifiziert oder abweichend", row.username());
            }
        }
        if (repo.linkUser(t, row.id(), issuer, subject) != 1) {
            throw denied("gleichzeitige Bindung oder Zustand geändert", row.username());
        }
        audit.record(t, new Actor(row.id(), row.username()), "USER_LINKED", "user_account", row.id(),
                Map.of("issuer", issuer, "subject", subject));
        return repo.findUser(t, row.id()).orElseThrow();
    }

    private static AccessDeniedProblem denied(String reason, String username) {
        LOG.warn("Erstbindung abgewiesen ({}){}", reason, username == null ? "" : " für Konto " + username);
        return new AccessDeniedProblem();
    }
}
