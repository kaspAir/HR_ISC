package org.teampulse.questionnaire;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Zusammensetzung des effektiven Fragebogens einer Organisationseinheit (Dok. 04 §2) – reine Logik, ohne
 * Datenbank und Spring:
 * <pre>
 * effektiv(u) = Kern ⊕ verbindliche Zusatzfragen der Vorfahren (von oben nach unten) ⊕ alle Zusatzfragen von u
 * </pre>
 * Innerhalb eines Abschnitts wird nach Reihenfolge der Kategorie und danach nach Position sortiert. Kommt eine Frage
 * mehrfach vor, gilt das erste Vorkommen. Kernfragen können durch Untereinheiten weder entfernt noch verändert werden,
 * da sie immer zuerst und unverändert aus der Kernversion übernommen werden (FB-03).
 */
public final class EffectiveQuestionnaire {

    private EffectiveQuestionnaire() {
    }

    /** Ein Eintrag eines Fragebogens, wie er in die Zusammensetzung eingeht. */
    public record Source(UUID questionVersionId, UUID questionId, int position, boolean bindingForDescendants,
                         int categorySortOrder) {
    }

    public enum Origin { CORE, INHERITED, OWN }

    /** Ergebnis mit Herkunft (FB-07): Kern, von Vorfahre vererbt, eigene Zusatzfrage. */
    public record Entry(UUID questionVersionId, UUID questionId, Origin origin, UUID originOrgUnitId) {
    }

    /**
     * @param core        Einträge des Kernfragebogens (oder leer)
     * @param pathRootToU Pfad von der Wurzel bis einschliesslich u
     * @param supplements Einträge der Zusatzfragebogen je OE (nur vorhandene)
     */
    public static List<Entry> compose(Collection<Source> core, List<UUID> pathRootToU, Map<UUID, ? extends Collection<Source>> supplements) {
        List<Entry> result = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        Comparator<Source> order = Comparator.comparingInt(Source::categorySortOrder).thenComparingInt(Source::position);
        for (Source s : core.stream().sorted(order).toList()) {
            if (seen.add(s.questionId())) {
                result.add(new Entry(s.questionVersionId(), s.questionId(), Origin.CORE, null));
            }
        }
        for (int i = 0; i < pathRootToU.size(); i++) {
            UUID unit = pathRootToU.get(i);
            boolean own = i == pathRootToU.size() - 1;
            var items = supplements.get(unit);
            if (items == null) {
                continue;
            }
            for (Source s : items.stream().sorted(order).toList()) {
                if ((own || s.bindingForDescendants()) && seen.add(s.questionId())) {
                    result.add(new Entry(s.questionVersionId(), s.questionId(), own ? Origin.OWN : Origin.INHERITED, unit));
                }
            }
        }
        return result;
    }
}
