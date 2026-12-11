package org.teampulse.iam;

import org.teampulse.common.StructureSnapshot;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Reine Auswertungslogik für Berechtigungen (Dok. 02 §5) und Unvereinbarkeiten (SoD).
 * Ohne Datenbankzugriff, damit sie als unabhängiges Orakel und in Unit-Tests nutzbar ist.
 */
public final class GrantEvaluator {

    private GrantEvaluator() {
    }

    /** Deckt die Zuweisung die Einheit ab? unit == null fragt nach mandantenweiter Abdeckung. */
    public static boolean covers(Grant g, UUID unit, StructureSnapshot s) {
        if (g.tenantWide()) {
            return true;
        }
        if (unit == null) {
            return false;
        }
        if (g.orgUnitId().equals(unit)) {
            return true;
        }
        return g.includeDescendants() && s.contains(unit) && s.isAncestorOrSelf(g.orgUnitId(), unit);
    }

    public static boolean allows(Collection<Grant> grants, Permission p, UUID unit, StructureSnapshot s) {
        for (Grant g : grants) {
            if (g.validOn(s.date()) && g.permissions().contains(p) && covers(g, unit, s)) {
                return true;
            }
        }
        return false;
    }

    /** Deckt g die Einheit unit mitsamt ihren Nachfahren ab (für die Vergabe vererbter Zuweisungen)? */
    public static boolean coversSubtree(Grant g, UUID unit, StructureSnapshot s) {
        if (g.tenantWide()) {
            return true;
        }
        return unit != null && g.includeDescendants() && s.contains(unit) && s.isAncestorOrSelf(g.orgUnitId(), unit);
    }

    /** Überschneiden sich die Geltungsbereiche zweier Zuweisungen (Stichtagsstruktur)? */
    public static boolean overlaps(Grant a, Grant b, StructureSnapshot s) {
        if (a.tenantWide() || b.tenantWide()) {
            return true;
        }
        return covers(a, b.orgUnitId(), s) || covers(b, a.orgUnitId(), s);
    }

    public record SodViolation(String rule, String message) {
    }

    /**
     * Prüft SoD-1, SoD-2 und (falls aktiv) SoD-5 über alle nicht abgelaufenen Zuweisungen eines Benutzers.
     */
    public static List<SodViolation> sodViolations(Collection<Grant> grants, StructureSnapshot s, boolean sod5Active) {
        List<Grant> relevant = grants.stream().filter(g -> !g.expiredOn(s.date())).toList();
        List<SodViolation> v = new ArrayList<>();
        boolean sys = relevant.stream().anyMatch(g -> g.permissions().contains(Permission.SYS_OPERATE));
        boolean result = relevant.stream().anyMatch(g -> g.permissions().stream().anyMatch(Permission::isResultAccess));
        if (sys && result) {
            v.add(new SodViolation("SOD-1",
                    "Technische Administration ist mit Ergebniszugriff unvereinbar (IAM-06)."));
        }
        for (Grant a : relevant) {
            for (Grant b : relevant) {
                if (a.permissions().contains(Permission.PRIVACY_CONFIG)
                        && b.permissions().stream().anyMatch(Permission::isResultAccess) && overlaps(a, b, s)) {
                    v.add(new SodViolation("SOD-2",
                            "Datenschutzkonfiguration ist mit Ergebniszugriff im selben Geltungsbereich unvereinbar."));
                }
                if (sod5Active && a.permissions().contains(Permission.TOKEN_ISSUE)
                        && (b.permissions().contains(Permission.RESULT_READ) || b.permissions().contains(Permission.RESULT_EXPORT))
                        && overlaps(a, b, s)) {
                    v.add(new SodViolation("SOD-5",
                            "Ausgabe von Zugangscodes ist mit Ergebniszugriff im selben Geltungsbereich unvereinbar (E-05)."));
                }
            }
        }
        return v.stream().distinct().toList();
    }
}
