# 12 – Teststrategie: organisationsübergreifende Berechtigungen und statistische Datenschutzmechanismen

## 1. Ziele und Grundsätze

- Die beiden kritischsten Eigenschaften – **richtige Berechtigung** und **keine Rekonstruktion** –
  werden nicht nur beispielhaft, sondern **systematisch und generativ** getestet.
- Testdaten sind **ausschliesslich synthetisch** (Generator), nie produktive Daten.
- Alle Tests laufen in der Jenkins-Pipeline; Datenschutz- und Berechtigungstests sind Build-blockierend.

## 2. Testpyramide

| Ebene | Werkzeug (Vorschlag) | Inhalt |
|---|---|---|
| Unit | JUnit 5, AssertJ | Statistikformeln, Algorithmus A/B, Scope-Auflösung, Versionierung |
| Property-based | jqwik | Invarianten über zufällige Strukturen/Histogramme/Anfragen |
| Architektur | ArchUnit | Modulgrenzen, «nur disclosure liest Zähler», Prüfannotationen, `tenant_id` |
| Integration | Testcontainers (PostgreSQL, Keycloak) | DB-Trigger, Rollen, Transaktionen, OIDC |
| API/Contract | REST-assured, OpenAPI-Validierung | Berechtigungsmatrix, Fehlercodes |
| E2E | Playwright | Kernabläufe, Barrierefreiheit (axe) |
| Last | k6 oder Gatling | AK-NFR-1/2 |
| Sicherheit | SAST (Semgrep/SpotBugs), OWASP Dependency-Check, Trivy, ZAP-Baseline | ASVS L2 |
| Mutation | PIT | Disclosure- und Statistikmodul |

## 3. Berechtigungen (organisationsübergreifend) – TS-IAM

### TS-IAM-1 Berechtigungsmatrix-Test (generiert)

1. Synthetische Organisation: 4 Ebenen, 3 Bereiche, je 2–3 Value Streams, je 3–6 Teams; plus Querschnittsgruppen.
2. Benutzer-Fixture: für **jede Standardrolle** × {Wurzel, Bereich, Value Stream, Team} × {vererbt, nicht vererbt}
   sowie Kombinationen (2 Rollen, 2 Scopes, abgelaufene Zuweisung).
3. Für jeden API-Endpunkt × jedes Ziel-Objekt wird das **erwartete Ergebnis aus einem unabhängigen
   Orakel** (einfache Referenzimplementierung der Regel in Dok. 02 §5) berechnet und gegen die echte
   API geprüft. Erwartung: 100 % Übereinstimmung.
4. Spezialfälle: Gruppe mit einem Team ausserhalb des Scopes → 403; Ziel-OE verschoben → Wirkung gemäss E-06;
   archivierte OE; Mandant B.

### TS-IAM-2 Strukturänderungen während Gültigkeit

Zuweisung auf Bereich B; Team X wird von B nach C verschoben → Zugriff auf künftige Ergebnisse von X
entfällt, auf historische gemäss E-06. Test je Kombination.

### TS-IAM-3 SoD und Audit

Alle SoD-Kombinationen (Matrix) → erwartete Ablehnung; jede Änderung → genau ein Audit-Eintrag;
Kettenmanipulation wird erkannt.

### TS-IAM-4 Negativtests / Missbrauch

IDOR (fremde IDs), manipulierte JWT-Claims, abgelaufene Tokens, fehlende MFA, CSRF, Enumeration über
Fehlermeldungen (403 vs. 404 einheitlich).

## 4. Statistische Datenschutzmechanismen – TS-DS

### TS-DS-1 Golden Tests

Handberechnete Fälle: Rechenbeispiel Dok. 05 §4; Beispiel Dok. 07 §3; Gegenbeispiel Gleichgewichtung
(Satz 3); Grenzfälle n = k−1, k, k+1; NA-only; alle Antworten gleich; leere Teams.

### TS-DS-2 Angreifer-Simulator (Kern von DS-10)

Unabhängige Implementierung (eigenes Testmodul, keine Wiederverwendung des Produktionscodes):

```
für i in 1..N (N = 10 000 in CI, 1 000 000 nächtlich):
  erzeuge zufälligen Baum (≤ 12 Blätter), zufällige n_s ∈ [0, 15], k ∈ {5, 7}
  lasse Produktionscode Standardfreigabe berechnen
  erzeuge bis zu 30 zufällige Gruppenanfragen (frei, umgeschlüsselt), lasse Algorithmus B entscheiden
  M := Indikatormatrix aller freigegebenen Gruppen (Zeilen) über Blätter (Spalten)
  für jede Teilmenge U der Blätter mit 0 < n_U < k:          # ≤ 4 096 Teilmengen
     prüfe mit exakter rationaler Gauss-Elimination: rank(M) == rank(M ∪ {e_U})
     (d. h. e_U liegt NICHT im Zeilenraum) – sonst Fehlschlag mit Minimalbeispiel (Shrinking)
  zusätzlich: gleichgewichtete Werte als zusätzliche Zeilen mit Koeffizienten 1/n_s einfügen
```

Damit wird geprüft, dass **kein** gesperrtes Teilaggregat durch irgendeine Linearkombination
freigegebener Werte bestimmbar ist – unabhängig von der Atom-Argumentation des Produktionscodes.

**v0.2:** Die Zeilenraumprüfung bleibt bestehen, ist aber **nicht** alleiniger Sicherheitsnachweis.
Ergänzt durch TS-DS-7 (ganzzahlige Ableitung mit CP-SAT), TS-DS-8 (vollständige Enumeration als
Orakel), TS-DS-9 (Export-/Kanalkombination), TS-DS-10 (Teilnahmedifferenz), TS-DS-11
(Statusgleichheit) und TS-DS-12 (Restore) – Details in [Dokument 16 §5](16_Vertiefte-Offenlegungsanalyse.md).
Synthetische Teamgrössen 3–20 inkl. < 5 und niedrige Rücklaufquoten (O-04).

### TS-DS-3 Property-Tests der Invarianten

- Atomregel gilt nach jeder Operation.
- Register wächst monoton; Ergebnis von Algorithmus A ist deterministisch (gleiche Eingabe ⇒ gleiche Ausgabe, unabhängig von Einfügereihenfolge der Datensätze).
- Aggregation ist assoziativ: Aggregat(Bereich) = Aggregat(Σ Histogramme der Teams) exakt.
- Gewichtetes Mittel liegt zwischen min und max der Teammittel.

### TS-DS-4 Kanalparität

Für 500 zufällige Anfragen: UI-API, CSV, XLSX, PDF liefern identische Werte und Sperrstatus.

### TS-DS-5 Anonymität der Erhebung

- DB-Diff vor/nach Abgabe (nur Zähler + Token-Status).
- Log-Scan (App, Reverse Proxy im Testaufbau) auf Token-Muster und Antwortwerte.
- Schema-Check: keine Zeitstempelspalte an Token/Zähler; keine Spalte mit Respondent-Bezug.
- Laufende Kampagne: alle Ergebnis-Endpunkte 409.

### TS-DS-6 Realismus-Messung (kein Pass/Fail, sondern Entscheidungsgrundlage)

Simulation mit realistischen Teamgrössen (Verteilung vom PO, Annahme A-05) und Rücklaufquoten:
Anteil gesperrter Teams/Aggregate je Ebene für k = 5, 6, 7 und E-17-Varianten → Bericht an PO.

## 5. Weitere Prüfungen

- **Review des Konzepts** durch externe Datenschutz-/Statistik-Fachperson (O-03).
- **Pen-Test** vor Produktivsetzung (AK-NFR-3).
- **Usability-Test** der Transparenzseite mit 5 Personen aus der Zielgruppe (Verständnis der Zusagen).

## 6. Testumsetzung Inkrement 1

Für Inkrement 1 (ohne Umfragen/Auswertungen) gelten TS-IAM-1…4 sowie Struktur- und Architekturtests;
Ausführung lokal über Docker (`tools/test.ps1` / `tools/test.sh`) und in Jenkins identisch.
Ergebnisse: [docs/test/Testbericht-Inkrement-1.md](../test/Testbericht-Inkrement-1.md).

## 7. Umgebungen

| Umgebung | Zweck | Daten |
|---|---|---|
| lokal/CI | Unit bis E2E | synthetisch |
| Test | Integration, Abnahme durch PO | synthetisch |
| Produktion | Betrieb | echte Aggregate, nie in andere Umgebungen kopiert |
