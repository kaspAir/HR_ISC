package org.teampulse.common;

import java.time.LocalDate;
import java.util.UUID;

/** Liefert Struktur-Schnappschüsse; implementiert im Modul org. */
public interface StructureSnapshotProvider {
    StructureSnapshot snapshot(UUID tenantId, LocalDate date);

    /** Alle Stichtage ≥ d, an denen sich die Struktur ändert (für Prüfungen über künftige Stichtage, N-2/N-3). */
    java.util.List<LocalDate> changeDatesFrom(UUID tenantId, LocalDate d);
}
