package org.teampulse.common;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Unveränderliche Sicht auf die Organisationsstruktur zu einem Stichtag.
 * Reine Logik ohne Datenbankzugriff (unit-testbar).
 */
public final class StructureSnapshot {

    private final LocalDate date;
    private final Map<UUID, StructureNode> nodes;
    private final Map<UUID, List<UUID>> children;

    private StructureSnapshot(LocalDate date, Map<UUID, StructureNode> nodes) {
        this.date = date;
        this.nodes = nodes;
        Map<UUID, List<UUID>> ch = new HashMap<>();
        for (StructureNode n : nodes.values()) {
            if (n.parentId() != null) {
                ch.computeIfAbsent(n.parentId(), k -> new ArrayList<>()).add(n.id());
            }
        }
        this.children = ch;
    }

    public static StructureSnapshot of(LocalDate date, Collection<StructureNode> nodes) {
        Map<UUID, StructureNode> map = new HashMap<>();
        for (StructureNode n : nodes) {
            if (map.put(n.id(), n) != null) {
                throw new IllegalArgumentException("Doppelte Version für Einheit " + n.id() + " am " + date);
            }
        }
        return new StructureSnapshot(date, Collections.unmodifiableMap(map));
    }

    public LocalDate date() {
        return date;
    }

    public boolean contains(UUID id) {
        return id != null && nodes.containsKey(id);
    }

    public StructureNode get(UUID id) {
        return nodes.get(id);
    }

    public Collection<StructureNode> nodes() {
        return nodes.values();
    }

    public List<UUID> children(UUID id) {
        return children.getOrDefault(id, List.of());
    }

    /** Einheit selbst und alle Vorfahren (bricht bei Zyklus ab). */
    public List<UUID> ancestorsOrSelf(UUID id) {
        List<UUID> result = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        UUID current = id;
        while (current != null && nodes.containsKey(current) && seen.add(current)) {
            result.add(current);
            current = nodes.get(current).parentId();
        }
        return result;
    }

    public boolean isAncestorOrSelf(UUID ancestor, UUID unit) {
        return ancestorsOrSelf(unit).contains(ancestor);
    }

    /** Einheit selbst und alle Nachfahren. */
    public Set<UUID> descendantsOrSelf(UUID id) {
        Set<UUID> result = new LinkedHashSet<>();
        if (!nodes.containsKey(id)) {
            return result;
        }
        List<UUID> stack = new ArrayList<>(List.of(id));
        while (!stack.isEmpty()) {
            UUID cur = stack.remove(stack.size() - 1);
            if (result.add(cur)) {
                stack.addAll(children(cur));
            }
        }
        return result;
    }

    /**
     * Prüft die strukturellen Invarianten: vorhandene Eltern, keine Zyklen, gleiche Hierarchie,
     * keine aktive Einheit unter einer archivierten Einheit.
     */
    public List<String> violations() {
        List<String> v = new ArrayList<>();
        for (StructureNode n : nodes.values()) {
            if (n.parentId() == null) {
                continue;
            }
            StructureNode parent = nodes.get(n.parentId());
            if (parent == null) {
                v.add("PARENT_MISSING:" + n.id());
                continue;
            }
            if (!parent.hierarchyId().equals(n.hierarchyId())) {
                v.add("HIERARCHY_MISMATCH:" + n.id());
            }
            if (n.active() && !parent.active()) {
                v.add("ACTIVE_UNDER_ARCHIVED:" + n.id());
            }
        }
        // Zyklenerkennung: Jeder Pfad nach oben muss bei einer Wurzel enden.
        Set<UUID> ok = new HashSet<>();
        for (StructureNode n : nodes.values()) {
            Set<UUID> path = new LinkedHashSet<>();
            UUID cur = n.id();
            while (cur != null && !ok.contains(cur)) {
                if (!path.add(cur)) {
                    v.add("CYCLE:" + cur);
                    break;
                }
                StructureNode node = nodes.get(cur);
                cur = node == null ? null : node.parentId();
            }
            if (cur == null || ok.contains(cur)) {
                ok.addAll(path);
            }
        }
        return v;
    }
}
