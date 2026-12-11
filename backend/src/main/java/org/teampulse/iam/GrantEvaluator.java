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
     * Stichtage, an denen sich die Gültigkeit von Zuweisungen oder die Struktur ändern kann, im Intervall [from, to)
     * (to = null: unbefristet). Zwischen zwei aufeinanderfolgenden Stichtagen ist der Zustand konstant; es genügt
     * deshalb, an diesen Stichtagen zu prüfen (N-2, N-3).
     */
    public static java.util.SortedSet<java.time.LocalDate> relevantDates(java.time.LocalDate from, java.time.LocalDate to,
                                                                         Collection<Grant> grants,
                                                                         Collection<java.time.LocalDate> structureChanges) {
        java.util.SortedSet<java.time.LocalDate> dates = new java.util.TreeSet<>();
        dates.add(from);
        java.util.function.Consumer<java.time.LocalDate> add = d -> {
            if (d != null && d.isAfter(from) && (to == null || d.isBefore(to))) dates.add(d);
        };
        structureChanges.forEach(add);
        for (Grant g : grants) {
            add.accept(g.validFrom());
            add.accept(g.validTo());
        }
        return dates;
    }

    /**
     * N-2: Erster Stichtag in [from, to), an dem keine EIGENE gültige Zuweisung das Recht p für die Einheit
     * (bei Vererbung inkl. Teilbaum) abdeckt – oder null, wenn lückenlos abgedeckt. Lücken werden nicht überbrückt,
     * da jeder Stichtag einzeln eine gültige Zuweisung verlangt.
     */
    public static java.time.LocalDate firstUncoveredDate(Collection<Grant> grants, Permission p, UUID unit,
                                                         boolean subtree, java.util.SortedSet<java.time.LocalDate> dates,
                                                         java.util.function.Function<java.time.LocalDate, StructureSnapshot> snapshots) {
        for (java.time.LocalDate d : dates) {
            StructureSnapshot s = snapshots.apply(d);
            boolean ok = grants.stream().anyMatch(g -> g.validOn(d) && g.permissions().contains(p)
                    && (subtree && unit != null ? coversSubtree(g, unit, s) : covers(g, unit, s)));
            if (!ok) return d;
        }
        return null;
    }

    /**
     * Prüft SoD-1, SoD-2 und (falls aktiv) SoD-5 für die am Stichtag des Schnappschusses gültigen Zuweisungen.
     * Für Prüfungen über künftige Stichtage siehe {@link #relevantDates} (N-3).
     */
    public static List<SodViolation> sodViolations(Collection<Grant> grants, StructureSnapshot s, boolean sod5Active) {
        List<Grant> relevant = grants.stream().filter(g -> g.validOn(s.date())).toList();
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
