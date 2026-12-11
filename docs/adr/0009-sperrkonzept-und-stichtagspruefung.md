# ADR-0009: Sperrkonzept, zeitliche Vergabegrenzen und SoD über künftige Stichtage (N-1 bis N-3)

- **Status:** angenommen
- **Datum:** 2026-12-11
- **Anlass:** Freigabe der abschliessenden Nachbesserungen zu Inkrement 1 (N-1 bis N-3, E-30b)

## 1. Sperrkonzept (N-1)

**Invarianten:**
- I1: keine SoD-Verletzung (SoD-1, -2, -5), heute und an bereits geplanten künftigen Stichtagen
- I2: keine Vergabe über die eigene, zeitlich und räumlich gültige Berechtigung hinaus
- I3: strukturelle Gültigkeit (keine Zyklen u. a.)

**Betroffene Änderungen:**

| Änderung | Ort | Sperre |
|---|---|---|
| Rollenzuweisung, Widerruf | `IamService.assign/revoke` | Invarianten-Sperre |
| Rollendefinition anlegen/ändern | `IamService.createRole/updateRole` | Invarianten-Sperre |
| Strukturänderung (anlegen, ändern, verschieben, archivieren) | `OrgService` | Invarianten-Sperre (ersetzt die frühere Struktursperre) |
| Kontoverwaltung (anlegen, ändern, Status, Identität) | `IamService.createUser/updateUser` | Invarianten-Sperre |
| Sicherheitsrelevante Mandanteneinstellungen (`tenant_setting`) | Datenbank (kein API) | **Trigger** nimmt dieselbe Sperre (Migration V4) |
| Erstbindung beim Login | `UserResolver` | keine Invarianten-Sperre nötig; atomares bedingtes UPDATE |

**Mechanismus:**
- Die transaktionsgebundene PostgreSQL-Advisory-Sperre `pg_advisory_xact_lock(hashtext('invariants:<Mandant>'))` wird als **erste** Datenbankoperation der Transaktion erworben.
- Danach wird die pro Anfrage zwischengespeicherte Sicht (eigene Zuweisungen, Struktur) verworfen. Alle Prüfungen lesen so den Zustand **nach** Erwerb der Sperre.
- Prüfung und Änderung erfolgen in derselben Transaktion. Die Sperre wird erst bei Commit oder Rollback freigegeben.
- Isolationsstufe READ COMMITTED genügt: Jede Anweisung sieht alle vor ihr festgeschriebenen Änderungen. Alle konkurrierenden Schreiber derselben Invariante warten auf dieselbe Sperre.

**Sperrreihenfolge (Deadlock-Vermeidung in den kontrollierten Pfaden):**
1. Invarianten-Sperre (immer zuerst, höchstens eine je Transaktion und Mandant)
2. Zeilensperren durch die fachlichen Änderungen
3. Audit-Sperre (`audit:<Mandant>`), immer als letzter Schritt vor Commit

**Geltungsbereich der Aussage (präzisiert bei der Abnahme von Inkrement 1):** Die Deadlock-Freiheit gilt nur für die
tatsächlich kontrollierten Transaktions- und Sperrpfade dieses Stands. Das sind:
- die Dienstmethoden in `IamService` (Konten, Rollen, Zuweisungen),
- die Dienstmethoden in `OrgService` (Struktur),
- die Erstbindung in `UserResolver`,
- das Audit (`AuditService`),
- der Trigger auf `tenant_setting`.

Diese Pfade erwerben die Advisory-Sperren in der oben genannten festen Reihenfolge; es gibt je Ebene nur eine benannte
Sperre. Die Erstbindung nimmt nur eine Zeilensperre und danach die Audit-Sperre und passt in die Reihenfolge.

**Nicht** abgedeckt sind:
- Zeilensperren-Konflikte zwischen mehreren Zeilen innerhalb derselben Ebene. PostgreSQL erkennt solche Deadlocks und bricht eine Transaktion ab; das Ergebnis ist ein Fehler, keine Inkonsistenz.
- Direkte SQL-Zugriffe ausserhalb der Anwendung (Betrieb), ausser auf `tenant_setting`.
- Künftige Pfade, die die Reihenfolge nicht einhalten.

Neue invariantenrelevante Pfade müssen die Reihenfolge übernehmen. Das ist eine Review-Regel, kein automatischer Nachweis.

**Nachweis:** `ConcurrencyIT` startet je Szenario 6 Runden mit zwei gleichzeitigen Anfragen:
- parallele Zuweisungen zweier Administratoren
- Rollendefinition parallel zu einer Zuweisung
- Strukturänderung parallel zu einer Zuweisung

In jeder Runde ist genau eine Anfrage erfolgreich. Ein weiterer Test zeigt, dass eine Einstellungsänderung blockiert, solange die Sperre gehalten wird.

**Mutationstest:** Mit testweise deaktivierter Sperre scheitern alle drei Szenarien bereits in Runde 1 (beide Anfragen erfolgreich, also SoD-Verstoss). Die Tests erkennen den Fehler damit tatsächlich.

**Preis:** Invariantenrelevante Änderungen eines Mandanten laufen seriell. Bei administrativen Änderungsraten ist das unkritisch. Lesende Zugriffe sind nicht betroffen.

## 2. Zeitliche Vergabegrenzen (N-2)

Eine neue Zuweisung mit Gültigkeit `[von, bis)` (bis = offen ⇒ unbefristet) ist nur zulässig, wenn an **jedem relevanten Stichtag** im Intervall eine eigene, an diesem Tag gültige Zuweisung besteht. Diese muss
- `IAM_ASSIGN` und jedes weitergegebene Recht enthalten und
- den Zielbereich in der **an diesem Tag gültigen Struktur** abdecken, bei Vererbung inklusive Teilbaum.

**Relevante Stichtage:** `von`, alle Beginn- und Endtermine eigener Zuweisungen sowie alle Strukturänderungen im Intervall. Zwischen zwei relevanten Stichtagen ist der Zustand konstant; die Prüfung ist damit vollständig. Weil jeder Stichtag einzeln eine gültige Zuweisung verlangt, werden zeitliche Lücken nicht überbrückt.

**Abgedeckt:** befristete, unbefristete und künftig beginnende Zuweisungen auf beiden Seiten, sowie geplante Strukturänderungen, durch die der Zielbereich den eigenen Bereich verlässt.

**Fehlercode:** `VALIDITY_EXCEEDS_GRANTOR` mit dem ersten nicht gedeckten Stichtag und dem betroffenen Recht.

**Zusätzlich:** «Gültig ab» darf nicht in der Vergangenheit liegen.

## 3. SoD über künftige Stichtage (N-3, E-30b)

- SoD wird nicht mehr «alle nicht abgelaufenen Zuweisungen gleichzeitig» geprüft. Geprüft wird **an jedem relevanten Stichtag ab heute** mit den dann gültigen Zuweisungen und der dann gültigen Struktur.
- Das ist präziser, weil zeitlich getrennte Zuweisungen zulässig sind, und es ist vorausschauend, weil geplante Strukturänderungen und künftige Zuweisungen berücksichtigt werden.
- Anwendung:
  - **Rollenzuweisung:** Lehnt jeden Verstoss im resultierenden Bestand des Kontos ab. Die Meldung nennt den ersten Stichtag.
  - **Rollen- und Strukturänderung:** Lehnt ab, wenn die Änderung **neue** Verstösse erzeugt. Verglichen wird der Bestand vor und nach der Änderung innerhalb derselben Transaktion. Vorbestehende Verstösse (z. B. nach Aktivierung einer Einstellung) blockieren damit nicht jede weitere Arbeit; der SoD-Bericht weist sie aus.
- **Ablehnung ohne Offenlegung (E-30b):** Antwort `409 SOD_STRUCTURE` bzw. `SOD_VIOLATION` mit `details`:
  - `conflicts`: nur Konten, die die handelnde Person nach ADR-0008 sehen darf. Angegeben werden Benutzername, Regel, erster Stichtag und **nur die Zuweisungen in ihrem eigenen Bereich**. Damit kann sie den Konflikt gezielt bereinigen oder die zuständige Stelle benennen.
  - `accountsOutsideYourScope`: übrige Konten nur als Anzahl je Regel und Stichtag, ohne Namen, IDs oder Einheiten.
- Der **SoD-Bericht** zeigt bestehende und bereits absehbare künftige Konflikte mit erstem Stichtag.

## 4. Grenzen und Restrisiken

- Mandanteinstellungen haben kein API. Eine Änderung per SQL ist durch den Trigger serialisiert. Wird eine strengere Einstellung (z. B. SoD-5 = aktiv) eingeschaltet, während Konflikte bestehen, verhindert das System dies nicht. Die Konflikte erscheinen im SoD-Bericht und blockieren neue Zuweisungen an die betroffenen Konten. Das Abschalten bedarf laut E-05 einer organisatorischen Freigabe.
- Die Abfragebegrenzung der Suche (N-7) arbeitet im Arbeitsspeicher einer Instanz. Bei mehreren Instanzen ist ein gemeinsamer Zähler nötig (vor produktiver Skalierung).
- Die Prüfaufwände wachsen mit Anzahl Konten × relevante Stichtage. Für die Zielgrösse (Tausende Konten, wenige geplante Änderungen) ist das unkritisch; ab Inkrement 3 wird es gemessen.
