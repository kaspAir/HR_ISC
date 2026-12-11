package org.teampulse.iam;

import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Wirksame Rollenzuweisung eines Benutzers (Rolle × Geltungsbereich × Vererbung × Gültigkeit). */
public record Grant(UUID assignmentId, UUID roleId, String roleKey, Set<Permission> permissions,
                    UUID orgUnitId, boolean includeDescendants, LocalDate validFrom, LocalDate validTo) {

    public boolean tenantWide() {
        return orgUnitId == null;
    }

    public boolean validOn(LocalDate d) {
        return !validFrom.isAfter(d) && (validTo == null || validTo.isAfter(d));
    }

    public boolean expiredOn(LocalDate d) {
        return validTo != null && !validTo.isAfter(d);
    }
}
