# Testanleitung

Alle Tests laufen in Containern; lokal ist nur Docker nötig.

## 1. Unit-, Architektur- und Integrationstests (Backend) sowie Frontend-Tests

```bash
bash tools/test.sh
```

| Teil | Werkzeug | Inhalt |
|---|---|---|
| Unit | JUnit 5, AssertJ | `StructureSnapshot`, inkl. Property-Test mit 500 Zufallswäldern und 1000 Ebenen; `GrantEvaluator` (Abdeckung, Überschneidung, SoD); Audit-Hash und kanonisches JSON |
| Architektur | ArchUnit, Quelltext-Scan | Modulgrenzen, SQL nur in Repositories, keine organisationsspezifischen Begriffe, Mandantenbezug jeder SQL-Abfrage, öffentliche Endpunkte nur unter `/api/public` |
| Integration | Spring Boot Test, MockMvc, Testcontainers (PostgreSQL 18) | Organisationsmodell, Autorisierung, Rechtevergabe/SoD, Audit-Kette und Manipulationserkennung, DB-Rollentrennung, Mandantentrennung, Default-Deny, synthetischer Datensatz |
| Berechtigungsmatrix | `PermissionMatrixIT` | 9 Rollenvorlagen × 4 Geltungsbereiche × 8 Endpunkte × Ziele = 504 Prüfungen gegen ein unabhängiges Orakel |
| Frontend | Vitest, `tsc` | Baumaufbau, Filter, Rechteanzeige, Formatierung; Typprüfung |

Nur das Backend, schneller (ohne Integrationstests):

```bash
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W 2>/dev/null || pwd):/repo" -v teampulse-m2:/root/.m2 -w /repo/backend maven:3.9-eclipse-temurin-21 mvn -B test
```

Testberichte: `backend/target/surefire-reports` (Unit/Architektur), `backend/target/failsafe-reports` (Integration).

## 2. End-to-End-Tests (gegen die laufende lokale Umgebung)

```bash
docker compose up -d --build
bash tools/e2e.sh
```

- Playwright läuft im Netzwerk-Namensraum des Web-Containers und meldet sich echt über Keycloak an.
- Die Screenshots landen in `docs/screenshots/`, der JUnit-Bericht in `tools/e2e/test-results/`.
- Die Tests legen Daten an, zum Beispiel ein Team mit eindeutigem Namen, und sind wiederholbar.
- Für saubere Screenshots die Umgebung vorher zurücksetzen mit `docker compose down -v`.

## 3. Secret-Scan

```bash
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W 2>/dev/null || pwd):/repo" -w /repo zricethezav/gitleaks:latest detect --source /repo --no-banner --redact
```

## 4. Testdaten

Es werden ausschliesslich synthetische Daten verwendet (`testdaten/synthetische-organisation.json`):
- fiktive Organisation mit 3 Bereichen und 4 Value Streams
- 13 Teams mit Grössenbändern zwischen 1–4 und 20+, darunter 3 Teams unter 5 Personen (O-04)
- 9 synthetische Funktionskonten

Integrationstests erzeugen ihre Daten selbst, mit zufälligen Namen und in einer temporären Datenbank.
