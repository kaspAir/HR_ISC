package org.teampulse.audit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.teampulse.common.TenantContext;
import org.teampulse.iam.AuthorizationService;
import org.teampulse.iam.Permission;

import java.util.List;

@RestController
@RequestMapping("/api/audit")
public class AuditController {

    private final AuditService audit;
    private final AuthorizationService authz;
    private final TenantContext tenant;

    public AuditController(AuditService audit, AuthorizationService authz, TenantContext tenant) {
        this.audit = audit;
        this.authz = authz;
        this.tenant = tenant;
    }

    @GetMapping("/events")
    public List<AuditEvent> events(@RequestParam(required = false) Long before,
                                   @RequestParam(defaultValue = "100") int limit) {
        authz.requireTenantWide(Permission.AUDIT_READ);
        return audit.list(tenant.tenantId(), before, limit);
    }

    @GetMapping("/verify")
    public AuditService.VerificationResult verify() {
        authz.requireTenantWide(Permission.AUDIT_READ);
        return audit.verify(tenant.tenantId());
    }

    /** Kettenkopf zur externen Verankerung (E-08). */
    @GetMapping("/head")
    public AuditService.Head head() {
        authz.requireTenantWide(Permission.AUDIT_READ);
        return audit.head(tenant.tenantId());
    }
}
