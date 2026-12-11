# Inkrementbericht 2.1 – Fragebogenmanagement

**Datum:** 2026-12-11 · **Branch:** `feature/inkrement-2.1-fragebogen` · **Basis:** `v0.1.0` (Inkrement 1, abgenommen)
**Status:** zur Abnahme durch den PO · **Daten:** ausschliesslich synthetisch · keine produktive Nutzung

## 0. Abschluss Inkrement 1 (Auftrag Ziff. 2–4)

| Punkt | Erledigt |
|---|---|
| Merge `fix/inkrement-1-review` → `main` | Merge-Commit `d36e797`; Baum identisch mit dem abgenommenen Stand `896263c` |
| Nachführungen Ziff. 3/4 | US-313 → Inkrement 5; R-17 akzeptiert; R-16 vor Inkrement 3 (neu **US-319**, fail closed); neu **US-318** (Verschärfung bestehender SoD-Konflikte: Vorverlagerung, zusätzliche Zeiträume/Zuweisungen); ADR-0009 auf die kontrollierten Sperrpfade beschränkt; Inkrementplanung 2.1–2.4 |
| Regressionstest auf `main` | 137 Tests bestanden: 34 Unit/Architektur, 89 Integration, 7 Frontend, 7 E2E |
| Secret-Scan | gitleaks über alle Commits: ohne Befund |
| Tag | `v0.1.0` auf `b3c6fd3` (`main`), gepusht |
| README/Status | aktualisiert |
| Entwicklungsbranch | `feature/inkrement-2.1-fragebogen` |

## 1. Implementierte Funktionen (Inkrement 2.1)

| Nr. | Funktion | Umsetzung |
|---|---|---|
| 1 | Fragekategorien | Kern und je OE; Schlüssel, Bezeichnungen DE/FR/IT/EN, Reihenfolge, Archivierung |
| 2 | Organisationsweite Kernfragen | Nur mit mandantenweitem `QNR_EDIT_CORE` |
| 3 | Zusatzfragen beliebiger OE | Mit `QNR_EDIT_SUPPLEMENT` auf der OE, inklusive Vererbung der Berechtigung |
| 4 | Vererbung entlang der Hierarchie | Kern + verbindliche Zusatzfragen aller Vorfahren + eigene Zusatzfragen; nicht verbindliche gelten nur für die Einheit selbst |
| 5 | Stabile Identifikatoren | Fragenschlüssel (z. B. `KERN.ZUS.01`) und UUID, unveränderlich über alle Versionen |
| 6, 7 | Versionierung, Entwürfe | Je Frage und Fragebogen höchstens ein Entwurf. Veröffentlichen setzt eine SHA-256-Prüfsumme. Eine neue Version entsteht aus der veröffentlichten; Entwürfe lassen sich verwerfen. |
| 8 | Unveränderlichkeit | Dienst und SQL-Bedingung; **DB-Trigger** sperren veröffentlichte Frage- und Fragebogenversionen und deren Positionen, auch für die Laufzeitrolle |
| 9 | Skala | 1–5 (trifft gar nicht zu … trifft voll zu), «Nicht beurteilbar» je Frage wählbar, unbeantwortet stets zulässig |
| 10 | Vergleichbarkeitserklärungen | Antrag mit Begründung; Genehmigung/Ablehnung nur durch eine **andere** berechtigte Person (Dienst + DB-Check); entschiedene Erklärungen unveränderlich; Skalen-/Polaritätswechsel nicht erklärbar; Vergleichbarkeitsfamilien |
| 11 | Vorschau | Effektiver Fragebogen einer OE zum Stichtag. Herkunft je Frage (Kern / vererbt von X / eigene), Kategorie, Version, Hinweise (Länge > 25, fehlender Kern). Optional mit eigenen Entwürfen. |
| 12 | Reihenfolge | Kategorie-Reihenfolge und Position im Fragebogen (↑/↓), «Auf neueste Version» |
| 13 | Archivierung | Fragen und Kategorien; gesperrt für neue Entwürfe, Historie bleibt |
| 14 | Berechtigungen | Serverseitig entlang der Hierarchie (ADR-0010 §6); unbekannte Objekte ohne Existenzauskunft |
| 15 | Benutzeroberfläche | Neue Seite «Fragebogen» mit den Reitern Fragen, Kategorien, Fragebogen, Vorschau und Vergleichbarkeit |

- **Protokollierung:** Jede Änderung erzeugt einen Audit-Eintrag, insgesamt 15 neue Ereignistypen (`QNR_*`).
- **Daten statt Code:** Fragen stehen nicht im Code. Synthetische Beispielfragen sind Teil des Testdatensatzes:
  - 6 Kategorien, 9 Fragen, 4 Fragebogen auf 4 Ebenen
  - zusätzlich zwei Kernverantwortliche für das Vier-Augen-Prinzip

## 2. Architekturentscheidungen und Dokumentation

- **Neu ADR-0010:** Fragebogenmodell, Versionierung, Unveränderlichkeit, Vererbung, Vergleichbarkeit, Berechtigungen.
- **Nachgeführt:**
  - Dok. 04 §7 (Präzisierungen der Umsetzung)
  - Backlog: US-401…412 umgesetzt, US-406 nur teilweise
  - Akzeptanzkriterien AK-FB-6…10
  - Inkrementplanung, Betriebsanleitung (neue synthetische Konten)
- **Migration V5:** Tabellen, Trigger, Rechte.

## 3. Testnachweise (ausgeführt am 2026-12-11)

| Suite | Inkrement 1 (`v0.1.0`) | Inkrement 2.1 | Ergebnis |
|---|---|---|---|
| Backend Unit + Architektur | 34 | 38 | ✅ 38 bestanden |
| Backend Integration | 89 | 99 | ✅ 99 bestanden |
| Frontend (Typprüfung + Vitest) | 7 | 7 | ✅ bestanden |
| End-to-End (frische Umgebung, echte Anmeldung) | 7 | 11 | ✅ 11 bestanden |
| **Total** | **137** | **155** | **155 bestanden, 0 fehlgeschlagen** |

Weitere Kennzahlen:
- Berechtigungsmatrix: **760 Prüfungen** (inkl. Kern- und Zusatzfragen-Endpunkten), 0 Abweichungen.
- Endpunktabdeckung: **50 Endpunkte** (davon 24 neu), 0 Befunde.

**Neue Tests (18):**

| Test | Fälle | Nachweis |
|---|---|---|
| `EffectiveQuestionnaireTest` (Unit) | 4 | Vererbung über **vier Ebenen**; nicht verbindliche Fragen nur auf eigener Ebene; Kernfragen zuerst und nicht überschreibbar; Sortierung |
| `QuestionnaireIT` | 10 | Entwurf → Veröffentlichung → neue Version (stabile ID, Historie, Mehrsprachigkeit); **Unveränderlichkeit per DB-Trigger als Laufzeitrolle** (Update/Delete von Version, Positionen, Fragebogenversion); Veröffentlichung nur mit veröffentlichten Fragen; Archivierung; **Vererbung über Wurzel → Bereich → VS → Team** per API-Vorschau; Kernfragen durch Untereinheiten weder änderbar noch in Zusatzfragebogen aufnehmbar; Berechtigungen entlang der Hierarchie inkl. Negativtests; **Vier-Augen-Prinzip** (Selbstgenehmigung 409, Unberechtigte 403, Zweitperson 200, DB-Check, Unveränderlichkeit, Audit); Skalen-/Polaritätswechsel und Entwürfe nicht erklärbar; Reihenfolge |
| `PermissionMatrixIT` (+2 Endpunkte) | – | Kernfrage nur mit mandantenweitem `QNR_EDIT_CORE`; Zusatzfrage nur im Bereich |
| E2E | 4 | Kernfrage neu versionieren, Kernfragebogen mit neuer Version veröffentlichen, Antrag und abgelehnte Selbstgenehmigung; Genehmigung durch zweite Person; Führung sieht vererbten Fragebogen eines Teams (8 Fragen, Herkunft, «vergleichbar erklärt») und kann Kern nur lesen (UI und direkte API); Zusatzfragebogen des eigenen VS |

**Gefundene und behobene Fehler während des Inkrements:**
1. `GET /api/qnr/scope` antwortete auch Konten ohne jedes Fragebogenrecht mit 200. Der automatische Endpunkt-Abdeckungstest hat das erkannt; jetzt Antwort 403.
2. Die Vorschau zeigte bei vererbten Fragen aus nicht lesbaren übergeordneten Einheiten nur «Einheit». Der Herkunftsname wird jetzt ausgegeben (Begründung in ADR-0010 §4).
3. Die Erfolgsmeldung nach dem Veröffentlichen eines Fragebogens verschwand (UI).

**Secret-Scan:** gitleaks über die Historie aller Branches ohne Befund; nur synthetische Daten.

## 4. Screenshots

Neu in [`docs/screenshots`](screenshots/), alle durch den E2E-Test erzeugt:

| Datei | Inhalt |
|---|---|
| `16-fragebogen-kernfragen.png` | Kernfragen mit Versionsstatus |
| `17-fragebogen-versionen.png` | Frage mit zwei Versionen (Historie, Prüfsumme) |
| `17b-kernfragebogen-entwurf.png` | Entwurf einer neuen Kernfragebogen-Version mit Reihenfolge und Versionsanzeige |
| `18-vergleichbarkeit-vier-augen.png` | Antrag; Selbstgenehmigung abgelehnt |
| `19-fragebogen-vorschau-team.png` | Effektiver Fragebogen Team Atlas mit Herkunft und Skala |
| `20-zusatzfragebogen.png` | Zusatzfragebogen VS Zahlungsverkehr mit «verbindlich» |

Die Screenshots 01–15 wurden beim selben Lauf neu erzeugt; der Inhalt ist unverändert.

## 5. Offene Punkte und Einschränkungen

| Nr. | Punkt | Behandlung |
|---|---|---|
| 1 | Der definitive Kernfragenkatalog fehlt (O-06); bisher nur synthetische Beispielfragen. Ein Import-Werkzeug für den Katalog fehlt noch. | Lieferung PO; Import bei Bedarf in 2.2 |
| 2 | Kein zeichengenauer Text-Diff zwischen Versionen (US-406 teilweise) | Stufe 2 |
| 3 | Die Oberfläche ist nur auf Deutsch. FR/IT/EN lassen sich je Frage erfassen; Kategorien in der UI nur DE/FR. | Inkrement 5 |
| 4 | Die Längenbegrenzung (25 Fragen) ist nur ein Hinweis; blockierend erst bei Kampagnen | Inkrement 2.2 |
| 5 | Zusatzfragebogen lassen sich nicht archivieren; ein Fragebogen kann aber leer veröffentlicht werden. | bei Bedarf |
| 6 | Fragebogenänderungen sind nicht invariantenrelevant und laufen ohne IAM-Sperre (Zeilensperren je Frage/Fragebogen) | bewusst, ADR-0010 |
| 7 | Unverändert offen: E-19, E-26 (vor 2.3), E-27; US-313 (Inkrement 5), US-318/US-319 (vor Inkrement 3); MFA, Jenkins-Lauf, externe Audit-Verankerung | – |

## 6. Commit-Referenz

Branch `feature/inkrement-2.1-fragebogen`. Commit «Inkrement 2.1: Fragebogenmanagement»; die Kurz-ID steht im Abschluss des Chats bzw. in `git log`. Es gibt keinen Merge nach `main`. Inkrement 2.2 beginnt erst nach ausdrücklicher Freigabe.
