package org.teampulse.iam;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.teampulse.common.AccessDeniedProblem;
import org.teampulse.common.StructureSnapshot;
import org.teampulse.common.StructureSnapshotProvider;
import org.teampulse.common.TenantContext;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Zentrale serverseitige Berechtigungsprüfung (IAM-05). Default-Deny: Ohne passende Zuweisung
 * wird {@link AccessDeniedProblem} geworfen. Jede Prüfung wird für die Web-Schicht vermerkt.
 */
@Service
public class AuthorizationService {

    private static final String ATTR_USER = AuthorizationService.class.getName() + ".user";
    private static final String ATTR_GRANTS = AuthorizationService.class.getName() + ".grants";
    private static final String ATTR_SNAPSHOT = AuthorizationService.class.getName() + ".snapshot";

    private final UserResolver resolver;
    private final IamRepository repo;
    private final TenantContext tenant;
    private final StructureSnapshotProvider structure;
    private final Clock clock;

    public AuthorizationService(UserResolver resolver, IamRepository repo, TenantContext tenant,
                                StructureSnapshotProvider structure, Clock clock) {
        this.resolver = resolver;
        this.repo = repo;
        this.tenant = tenant;
        this.structure = structure;
        this.clock = clock;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public CurrentUser currentUser() {
        return cached(ATTR_USER, () -> {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !(auth.getPrincipal() instanceof Jwt jwt)) {
                throw new AccessDeniedProblem();
            }
            return resolver.resolve(jwt);
        });
    }

    public List<Grant> currentGrants() {
        return cached(ATTR_GRANTS, () -> repo.grantsOfUser(tenant.tenantId(), currentUser().id()));
    }

    public StructureSnapshot todaySnapshot() {
        return cached(ATTR_SNAPSHOT, () -> structure.snapshot(tenant.tenantId(), today()));
    }

    /** Recht p auf Einheit unit (null = mandantenweit) erforderlich. */
    public void require(Permission p, UUID unit) {
        AuthorizationTracker.markChecked();
        if (!GrantEvaluator.allows(currentGrants(), p, unit, todaySnapshot())) {
            throw new AccessDeniedProblem();
        }
    }

    /**
     * Recht p auf der Einheit und auf <b>allen</b> ihren heutigen Nachfahren erforderlich – für Operationen,
     * die einen ganzen Teilbaum betreffen (z. B. Verschieben, B-003).
     */
    public void requireSubtree(Permission p, UUID unit) {
        require(p, unit);
        StructureSnapshot s = todaySnapshot();
        for (UUID u : s.descendantsOrSelf(unit)) {
            if (!GrantEvaluator.allows(currentGrants(), p, u, s)) {
                throw new AccessDeniedProblem();
            }
        }
    }

    public void requireTenantWide(Permission p) {
        require(p, null);
    }

    /** Recht p in irgendeinem Geltungsbereich erforderlich (z. B. für gefilterte Listen). */
    public void requireAnywhere(Permission p) {
        AuthorizationTracker.markChecked();
        LocalDate d = today();
        boolean any = currentGrants().stream().anyMatch(g -> g.validOn(d) && g.permissions().contains(p));
        if (!any) {
            throw new AccessDeniedProblem();
        }
    }

    public boolean allows(Permission p, UUID unit) {
        return GrantEvaluator.allows(currentGrants(), p, unit, todaySnapshot());
    }

    public boolean allowsIn(Permission p, UUID unit, StructureSnapshot snapshot) {
        return GrantEvaluator.allows(currentGrants(), p, unit, snapshot);
    }

    public boolean holdsTenantWide(Permission p) {
        return allows(p, null);
    }

    /** Einheiten des Schnappschusses, für die p gilt. */
    public Set<UUID> coveredUnits(Permission p, StructureSnapshot s) {
        AuthorizationTracker.markChecked();
        Set<UUID> result = new HashSet<>();
        for (var node : s.nodes()) {
            if (GrantEvaluator.allows(currentGrants(), p, node.id(), s)) {
                result.add(node.id());
            }
        }
        return result;
    }

    /** Für Endpunkte, die nur Authentisierung, aber kein Recht verlangen (z. B. /api/me). */
    public void authenticatedOnly() {
        AuthorizationTracker.markChecked();
        currentUser();
    }

    /** Nach Änderungen die zwischengespeicherte Sicht verwerfen. */
    public void invalidate() {
        RequestAttributes ra = RequestContextHolder.getRequestAttributes();
        if (ra != null) {
            ra.removeAttribute(ATTR_GRANTS, RequestAttributes.SCOPE_REQUEST);
            ra.removeAttribute(ATTR_SNAPSHOT, RequestAttributes.SCOPE_REQUEST);
        }
    }

    @SuppressWarnings("unchecked")
    private <T> T cached(String key, Supplier<T> supplier) {
        RequestAttributes ra = RequestContextHolder.getRequestAttributes();
        if (ra == null) {
            return supplier.get();
        }
        Object v = ra.getAttribute(key, RequestAttributes.SCOPE_REQUEST);
        if (v == null) {
            v = supplier.get();
            ra.setAttribute(key, v, RequestAttributes.SCOPE_REQUEST);
        }
        return (T) v;
    }
}
