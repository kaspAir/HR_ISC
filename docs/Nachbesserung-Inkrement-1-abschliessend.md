# Konsolidierter Nachbesserungsbericht Inkrement 1 (N-1 bis N-7)

**Datum:** 2026-12-11
**Branch:** `fix/inkrement-1-review`; die Commit-Referenz steht in §5.
**Grundlage:** Freigabe der abschliessenden Nachbesserungen sowie die PO-Entscheide E-28, E-30, E-30a und E-30b
**Daten:** ausschliesslich synthetisch
**Umfang:** keine neuen Produktfunktionen ausser den genehmigten:
- Bindungsmodi und Identitätszuordnung (US-314)
- Recht `IAM_USER_ADMIN` (US-315)

Vorangehende Berichte: [Nachbesserung B-001…B-003](Nachbesserung-Inkrement-1.md), [Beurteilung Zwischenreview](Beurteilung-Zwischenreview-Inkrement-1.md).

## 1. Umgesetzte Korrekturen

| Nr. | Inhalt | Umsetzung |
|---|---|---|
| **N-1** Konsistenz bei parallelen Änderungen | Eine transaktionsgebundene Invarianten-Sperre je Mandant wird als **erste** Operation erworben bei: Rollenzuweisung, Widerruf, Rollenanlage, Rollenänderung, allen Strukturänderungen und der Kontoverwaltung. Änderungen an `tenant_setting` nehmen dieselbe Sperre per **DB-Trigger** (Migration V4). Nach dem Erwerb wird die zwischengespeicherte Sicht verworfen; Prüfung und Änderung erfolgen in derselben Transaktion. | Sperrreihenfolge Invarianten-Sperre → Zeilensperren → Audit-Sperre (keine Deadlocks), ADR-0009 §1 |
| **N-2** Zeitliche Berechtigungsgrenzen | Die Gültigkeit `[von, bis)` einer neuen Zuweisung muss **an jedem relevanten Stichtag** durch eine eigene, an diesem Tag gültige Zuweisung gedeckt sein. Das gilt für `IAM_ASSIGN` **und** jedes weitergegebene Recht, im Zielbereich der dann gültigen Struktur. Lücken werden nicht überbrückt. Befristete, unbefristete und künftige Zuweisungen sind berücksichtigt, ebenso geplante Strukturänderungen. «Gültig ab» darf nicht in der Vergangenheit liegen. | `VALIDITY_EXCEEDS_GRANTOR`, ADR-0009 §2 |
| **N-3** SoD und künftige Strukturen | SoD wird an jedem relevanten Stichtag ab heute geprüft, mit den dann gültigen Zuweisungen und der dann gültigen Struktur. Rollenzuweisungen lehnen jeden Verstoss ab. Rollen- und Strukturänderungen lehnen **neue** Verstösse ab (E-30b). Die Ablehnung nennt nur Konten und Zuweisungen im eigenen Bereich; übrige Konten erscheinen nur als Anzahl. Der SoD-Bericht zeigt künftige Konflikte mit Stichtag. | `SOD_STRUCTURE`, `SOD_VIOLATION`, `SOD_5` …, ADR-0009 §3 |
| **N-4** Testuhr | Steuerbare Uhr im Testkontext. Tests decken Rechte vor und nach einer geplanten Verschiebung, das Ende befristeter Zuweisungen in laufender Sitzung und künftig beginnende Zuweisungen ab. | `TestClock`, `TemporalAndFutureIT` |
| **N-5** Bindungsmodi (E-28) | `SUBJECT` (Standard): Identität vorab über `issuer`/`sub`, keine Erstbindung. `VERIFIED_EMAIL`: erfasste E-Mail ist Pflicht, verifiziert, und der Aussteller muss vertrauenswürdig sein. `USERNAME_DEV`: nur mit `teampulse.environment=development`. **Startverweigerung** bei unzulässiger Konfiguration; ebenso bei synthetischen Daten ausserhalb `development` und bei nicht bindbarer Bootstrap-Administration. Identität ist erfassbar bzw. nachträglich zuordenbar (nur Benutzeradministration, nur ungebundene Konten). Bestehende Bindung ist unveränderlich (`BINDING_LOCKED` → US-313). | `BindingPolicy`, `UserResolver`, ADR-0008 §2a |
| **N-6** Kontoverwaltung (E-30, E-30a) | Neues Recht `IAM_USER_ADMIN` und Rollenvorlage «Benutzeradministration». Deaktivierung, Reaktivierung, E-Mail, Identität und Erneuerung der Bindungsfrist **nur** mit mandantenweitem `IAM_USER_ADMIN`. Rollenvergabe (`IAM_ASSIGN`) und Kontoverwaltung sind getrennt. Bereichsadministrationen ändern höchstens den Anzeigenamen vollständig verwalteter Konten. Die E-Mail wird nur der Benutzeradministration ausgeliefert. Angepasst wurden Rollenvorlagen, Bootstrap, Matrix und Oberfläche (Schaltflächen, Navigation, Erfassungs- und Zuordnungsdialog). | ADR-0008 §1 |
| **N-7** Benutzersuche | Nur exakter Benutzername: Formatprüfung (400) und SQL-Gleichheit. Antwort nur `id`, `username`, `displayName`. Audit `USER_LOOKUP` mit Person, gefundenem Konto und `found`, **ohne Suchbegriff**. Begrenzung 30 Suchen je Person und Stunde (429). | ADR-0008 §1 |

## 2. Aktualisierte Architekturentscheidungen und Dokumente

| Dokument | Änderung |
|---|---|
| **ADR-0009 (neu)** | Sperrkonzept, Sperrreihenfolge, Deadlock-Vermeidung, zeitliche Vergabegrenzen, SoD über Stichtage, Grenzen |
| ADR-0008 | E-28 umgesetzt (§2a), E-30/E-30a umgesetzt, Suche |
| ADR-0004 | Nachtrag: Bindung nur noch in Entwicklung über Benutzernamen |
| Register (Dok. 14) | E-28, E-30, E-30a, E-30b entschieden und umgesetzt; neue Restrisiken R-16, R-17 |
| Backlog (Dok. 09) | US-314 bis US-317 umgesetzt; US-313 (Wiederherstellung der Bindung) offen |
| Akzeptanzkriterien (Dok. 11) | AK-IAM-10 bis AK-IAM-15 |
| Rollenkonzept (Dok. 02) | Recht `IAM_USER_ADMIN`, Rollenvorlage Benutzeradministration |
| Betriebsanleitung | neue Umgebungsvariablen, synthetisches Konto `benutzerverwaltung` |
| Migration V4 | Einstellungs-Trigger, Rollenvorlage `USER_ADMIN` |

## 3. Testfälle und tatsächliche Ergebnisse (ausgeführt am 2026-12-11)

| Suite | vorher | nachher | Ergebnis |
|---|---|---|---|
| Backend Unit + Architektur | 28 | 34 | ✅ 34 bestanden |
| Backend Integration (Testcontainers, direkte API-Aufrufe) | 61 | 89 | ✅ 89 bestanden |
| Frontend (Typprüfung + Vitest) | 7 | 7 | ✅ bestanden |
| End-to-End (Playwright, echte Keycloak-Anmeldung, frische Umgebung) | 5 | 7 | ✅ 7 bestanden |
| **Total** | **101** | **137** | **137 bestanden, 0 fehlgeschlagen** |

Weitere Kennzahlen:
- Berechtigungsmatrix: 600 Prüfungen (10 Rollenvorlagen × 4 Bereiche × 9 Endpunkte × Ziele), 0 Abweichungen vom Orakel.
- Endpunktabdeckung: 26 Endpunkte, 0 Befunde.

**Neue Tests (36):**

| Test | Fälle | Prüft |
|---|---|---|
| `ConcurrencyIT` | 4 | N-1: je 6 Runden paralleler Zuweisungen zweier Administratoren, Rollendefinition parallel zu Zuweisung, Strukturänderung parallel zu Zuweisung (je genau ein Erfolg); Einstellungsänderung blockiert unter gehaltener Sperre |
| `TemporalAndFutureIT` | 12 | N-2: eigene Befristung, Lücken, weitergegebene Rechte, geplante Strukturänderung. N-3/E-30b: künftige Verschiebung mit Konflikt (Details), Offenlegungsgrenzen (ohne IAM_ASSIGN nur Anzahl; teilweise sichtbar nur eigene Zuweisungen), Zuweisung gegen geplante Verschiebung, zeitlich getrennte Zuweisungen, SoD-Bericht mit Stichtag. N-4: Rechte nach Stichtag, Ablauf in laufender Sitzung, künftiger Beginn |
| `SubjectModeIT` | 3 | N-5 (produktive Konfiguration): vorab zugeordnete Identität; keine Bindung über Benutzername/E-Mail; Identität nur durch Benutzeradministration, keine Duplikate, `BINDING_LOCKED`, nachträgliche Zuordnung |
| `VerifiedEmailModeIT` | 2 | N-5: ohne E-Mail keine Bindung; fremder Aussteller/unverifiziert abgelehnt, verifiziert und gleich zulässig |
| `UserAdminAndLookupIT` | 7 | N-6: Rollenvergabe ohne Kontoverwaltung, Benutzeradministration ohne Rollenvergabe, Bindung unveränderlich, Fristerneuerung nur durch Benutzeradministration. N-7: Wildcards/Teilsuche, Minimalantwort, Protokollierung ohne Suchbegriff, Begrenzung 429 |
| `BindingPolicyTest` (Unit) | 6 | Standard SUBJECT, USERNAME_DEV nur in development, Testdaten nur in development, Bootstrap bindbar, vertrauenswürdige Aussteller, **Anwendungskontext startet nicht** |
| E2E | 2 | Bereichsadministration: direkte API-Aufrufe Deaktivierung/E-Mail → 403, Minimalsuche, Wildcard 400. Benutzeradministration: verwaltet Konten, keine Rollen (UI und API). Screenshot `15-benutzeradministration.png` |

**Nachvollziehbar angepasste bestehende Tests:**

| Test | Anpassung | Grund |
|---|---|---|
| `UserScopeIT.fremdeKontenWederAendernNochDeaktivieren` | Deaktivierung im eigenen Bereich jetzt 403; Änderung des Anzeigenamens 200 bzw. 403 | E-30 (Deaktivierung nur durch Benutzeradministration) |
| `UserScopeIT.bereichsbezogeneZuweisung…` | Erwartet die Minimalantwort `{id, username, displayName}` | N-7 |
| `PermissionMatrixIT` | Neue Rollenvorlage `USER_ADMIN` (automatisch), Orakel für «GET users» (IAM_ASSIGN irgendwo **oder** mandantenweites IAM_USER_ADMIN), neuer Endpunkt «PUT user email» | E-30a |
| `AbstractIT` | Testbasis: steuerbare Uhr; Entwicklungsmodus `USERNAME_DEV` als Standard (Modi SUBJECT/VERIFIED_EMAIL in eigenen Klassen); `newAdmin` erhält wie der Bootstrap zusätzlich `USER_ADMIN` | N-4, N-5, E-30a |

**Mutationsnachweis zu N-1:** Mit testweise deaktivierter Invarianten-Sperre scheitern alle drei Paralleltests bereits in Runde 1, weil beide Anfragen erfolgreich sind. Die Sperre wurde danach wiederhergestellt; der eingecheckte Stand enthält sie.

**Sicherheitsprüfungen vor dem Push:**
- gitleaks über die gesamte Historie: ohne Befund
- keine `.env`-Werte in der Historie
- nur synthetische E-Mail-Adressen (`.invalid`)

## 4. Verbleibende Einschränkungen und Restrisiken

| Nr. | Punkt | Bewertung / Behandlung |
|---|---|---|
| 1 | Das kontrollierte Verfahren zur Wiederherstellung oder Änderung einer Identitätsbindung (US-313) ist **nicht umgesetzt**. Bis dahin lässt sich eine falsche Bindung nur deaktivieren und durch ein neues Konto ersetzen. | Backlog, vor produktiver Nutzung |
| 2 | Das Einschalten einer strengeren SoD-Einstellung bei bestehenden Konflikten wird nicht verhindert (R-16). Der Bericht weist die Konflikte aus; neue Zuweisungen an betroffene Konten werden blockiert. | akzeptabel; Einstellungen nur durch den Betrieb |
| 3 | Abfragebegrenzung nur je Instanz (R-17) | vor horizontaler Skalierung |
| 4 | Invariantenrelevante Änderungen laufen je Mandant seriell. | bei administrativer Last unkritisch |
| 5 | Aufwand der Stichtagsprüfung wächst mit Konten × Stichtagen. | Messung ab Inkrement 3 |
| 6 | Weiterhin aus Inkrement 1: MFA im Entwicklungs-Realm nicht erzwungen (R-15), Jenkins nicht real ausgeführt (O-01), externe Audit-Verankerung offen (E-08), SAST/Barrierefreiheit/Last ab Inkrement 5 | unverändert |
| 7 | Offen bleiben E-19, E-26 und E-27. | Entscheid vor den betroffenen Funktionen |

## 5. Commit-Referenz

Branch `fix/inkrement-1-review`, Commit `Abschliessende Nachbesserung Inkrement 1 (N-1 bis N-7)`. Die Kurz-ID steht im Abschlussbericht des Chats bzw. in `git log`. Es gibt keinen Merge nach `main`.

## 6. Empfehlung

Ich empfehle, **Inkrement 1 nach dem unabhängigen Code-Review abschliessend freizugeben**:
- Die Befunde B-001 bis B-003 und die Nachbesserungen N-1 bis N-7 sind umgesetzt.
- Die zwei im Zwischenreview gefundenen echten Lücken (parallele Vergaben, zeitliche Grenzen) sind behoben und mit Paralleltests samt Mutationsnachweis belegt.
- Alle 137 Tests bestehen.

Vor der Freigabe ist zu entscheiden, ob US-313 zur Abnahme von Inkrement 1 gehört. Meine Empfehlung: nein. US-313 wird erst bei produktiver Nutzung zwingend und kann in Inkrement 5 (Betriebsreife) folgen.

Danach `fix/inkrement-1-review` nach `main` mergen und Inkrement 2 nur auf ausdrückliche Freigabe beginnen.
