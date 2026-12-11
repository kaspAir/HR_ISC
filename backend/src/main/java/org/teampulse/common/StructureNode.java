package org.teampulse.common;

import java.util.UUID;

/** Minimaler Strukturknoten für Berechtigungs- und Strukturprüfungen. */
public record StructureNode(UUID id, UUID parentId, UUID hierarchyId, boolean active) {
}
