package org.teampulse.common;

import java.time.LocalDate;
import java.util.UUID;

/** Liefert Struktur-Schnappschüsse; implementiert im Modul org. */
public interface StructureSnapshotProvider {
    StructureSnapshot snapshot(UUID tenantId, LocalDate date);
}
