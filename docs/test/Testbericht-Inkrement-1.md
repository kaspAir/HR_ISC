# Testbericht Inkrement 1

**Datum der Ausführung:** 2026-12-11
**Geprüfter Stand:** Commit `9f5af80` (Implementierung) und Folgecommit mit Bericht und Bereinigung
**Umgebung:** Windows 11, Docker 29.6.2, Compose 5.3.1. Alle Tests liefen in Containern (Maven/Temurin 21, Node 24, Playwright 1.66, PostgreSQL 18 über Testcontainers).
**Daten:** ausschliesslich synthetisch

## 1. Zusammenfassung

| Testart | Befehl | Anzahl | Ergebnis |
|---|---|---|---|
| Unit-Tests Backend | `bash tools/test.sh` (Surefire) | 14 | ✅ 14 bestanden |
| Architekturtests | ArchUnit/Quelltext-Scan (Surefire) | 8 | ✅ 8 bestanden |
| Integrationstests inkl. Berechtigungs- und Negativtests | Failsafe + Testcontainers | 45 | ✅ 45 bestanden |
| davon Berechtigungsmatrix | `PermissionMatrixIT` | 504 Einzelprüfungen | ✅ 0 Abweichungen vom Orakel |
| Frontend-Typprüfung | `tsc -b --noEmit` | – | ✅ fehlerfrei |
| Frontend-Unit-Tests | Vitest | 7 | ✅ 7 bestanden |
| End-to-End | `bash tools/e2e.sh` gegen `docker compose` | 4 | ✅ 4 bestanden |
| Secret-Scan | gitleaks (Git-Historie, 3 Commits) | – | ✅ «no leaks found» |
| Abgleich lokaler Passwörter | Suche aller `.env`-Werte in allen Commits | 6 Werte | ✅ keiner gefunden |
| Abhängigkeiten Frontend | `npm audit` | – | ✅ 0 bekannte Schwachstellen |

**Total automatisierte Testfälle: 78 bestanden, 0 fehlgeschlagen, 0 übersprungen.** Davon 67 im Backend, 7 im Frontend und 4 End-to-End. Hinzu kommen 504 Matrixprüfungen innerhalb eines Testfalls.

Auszug aus dem Protokoll des Gesamtlaufs (`tools/test.sh`, Exit-Code 0):

```
Tests run: 8,  Failures: 0 -- ArchitectureTest
Tests run: 2,  Failures: 0 -- AuditHashTest
Tests run: 7,  Failures: 0 -- StructureSnapshotTest
Tests run: 5,  Failures: 0 -- GrantEvaluatorTest
Tests run: 22, Failures: 0, Errors: 0, Skipped: 0
Tests run: 6,  Failures: 0 -- AuditAndDatabaseIT
Tests run: 11, Failures: 0 -- AuthorizationIT
Tests run: 2,  Failures: 0 -- EnforcementAndSeedIT
Tests run: 12, Failures: 0 -- IamRulesIT
Tests run: 12, Failures: 0 -- OrgStructureIT
Berechtigungsmatrix: 504 Prüfungen, 0 Abweichungen
Tests run: 2,  Failures: 0 -- PermissionMatrixIT
Tests run: 45, Failures: 0, Errors: 0, Skipped: 0
BUILD SUCCESS
✓ src/model.test.ts (7 tests)
```

End-to-End (Playwright, echte Anmeldung über Keycloak):

```
✓ Organisationsadministration: Struktur, Typen, Benutzer, Rollen, Audit (5.8s)
✓ Führungsperson sieht nur ihren Bereich und kann nichts ändern (784ms)
✓ Bereichsadministration verwaltet nur ihren Teilbaum (810ms)
✓ Technische Administration hat keinen fachlichen Zugriff (728ms)
4 passed (11.2s)
```

## 2. Abdeckung der Definition of Done und der Akzeptanzkriterien

| Kriterium | Nachweis | Status |
|---|---|---|
| Lokal anhand der Doku startbar | `docker compose up -d --build` nach der Anleitung; alle Dienste `healthy`; E2E-Lauf gegen diese Umgebung | ✅ |
| Administrative Anmeldung | E2E-Login über Keycloak (PKCE); `AuthorizationIT.kontobindung…` | ✅ |
| Hierarchische Verwaltung | `OrgStructureIT` (15 Ebenen, Anlegen, Ändern, Verschieben mit Stichtag, Archivieren, Historie); Unit-Test mit 1000 Ebenen; E2E | ✅ |
| Unzulässige Strukturen verhindert | Zyklen (auch mit künftigen Änderungen), Selbstbezug, fehlende Eltern, aktive Einheit unter archivierter, rückwirkende Änderung, überlappende Versionen (DB-Constraint); Property-Test mit 500 Zufallswäldern | ✅ |
| Serverseitige Durchsetzung | `PermissionMatrixIT` (504 Prüfungen), `AuthorizationIT`, Default-Deny-Test (`EnforcementAndSeedIT`) | ✅ |
| Automatisierte Negativtests | 401 ohne Anmeldung für alle Endpunkte, 403 ausserhalb des Bereichs, einheitliche 403 für unbekannte Objekte, deaktivierte/unbekannte Konten, Kontoübernahme, Selbstzuweisung, Rechteausweitung, SoD-1/2/5, Selbständerung von Rollen | ✅ |
| Tests ausgeführt und dokumentiert | dieses Dokument | ✅ |
| Keine Zugangsdaten / produktiven Personendaten | gitleaks, Passwortabgleich; Realm nur mit Platzhaltern; `.env` ignoriert; Testdatensatz-Test prüft die Kennzeichnung «synthetisch» | ✅ |
| ADR | `docs/adr/0001…0007` | ✅ |
| Offene Punkte dokumentiert | Inkrementbericht §5, Register Dok. 14 | ✅ |

Akzeptanzkriterien, die in Inkrement 1 automatisiert geprüft sind:

- **Organisation:** AK-ORG-1 (verbotene Begriffe im Code), AK-ORG-2, AK-ORG-3 (Strukturseite; Kampagnenteil erst ab Inkrement 2), AK-ORG-4 (Archivteil), AK-ORG-5, AK-ORG-6 (Schema ohne Teilnehmendendaten), AK-ORG-8
- **Berechtigungen:** AK-IAM-1 (ohne MFA, siehe §3), AK-IAM-2, AK-IAM-3, AK-IAM-4, AK-IAM-5, AK-IAM-6, AK-IAM-7
- **Architektur und Betrieb:** AK-ARC-7, AK-ARC-8, AK-ARC-9, AK-ARC-10

## 3. Nicht oder nur teilweise geprüft

| Punkt | Grund | Geplant |
|---|---|---|
| Jenkins-Pipeline real ausgeführt | Keine Jenkins-Instanz für das Projekt vorhanden (O-01). Das `Jenkinsfile` ist syntaktisch **nicht** gegen einen Jenkins validiert. Die Schritte entsprechen den lokal ausgeführten Befehlen. | sobald O-01 entschieden |
| MFA-Pflicht (AK-IAM-1, Teil MFA) | Entwicklungs-Realm ohne MFA (R-15) | vor produktiver Nutzung |
| SAST, OWASP Dependency-Check, Container-Scan | in Inkrement 1 nicht eingerichtet; nur gitleaks und `npm audit` | Inkrement 5 (US-1101) |
| Barrierefreiheit (axe, Screenreader) | nicht geprüft; semantisches HTML, Fokusrahmen und Kontraste berücksichtigt | Inkrement 5 |
| Lasttests (AK-NFR-1/2) | nicht Teil von Inkrement 1 | ab Inkrement 3 |
| Backup/Restore automatisiert (AK-ARC-4) | Befehle dokumentiert, Restore nicht automatisiert getestet | Inkrement 5 |
| Mutationstests | nicht eingerichtet | Inkrement 3 (Offenlegungsdienst) |

## 4. Nachtrag Nachbesserung (Review B-001 bis B-003, 2026-12-11)

Ausgeführt auf dem Branch `fix/inkrement-1-review`: 101 Testfälle, alle bestanden.

| Suite | Anzahl |
|---|---|
| Backend Unit + Architektur | 28 |
| Backend Integration | 61 |
| Frontend | 7 |
| End-to-End | 5 |

Die bisherigen 78 Testfälle bestehen weiterhin. Die neuen 23 Tests sind im [Nachbesserungsbericht](../Nachbesserung-Inkrement-1.md) §2 beschrieben.

## 5. Nachtrag abschliessende Nachbesserung (N-1 bis N-7, 2026-12-11)

Ausgeführt auf `fix/inkrement-1-review`: **137 Testfälle, alle bestanden.**

| Suite | Anzahl |
|---|---|
| Backend Unit + Architektur | 34 |
| Backend Integration | 89 |
| Frontend | 7 |
| End-to-End | 7 |

- Berechtigungsmatrix: 600 Prüfungen ohne Abweichung.
- Endpunktabdeckung: 26 Endpunkte ohne Befund.
- Mutationsnachweis: Ohne Invarianten-Sperre scheitern die Paralleltests.

Details und Liste der angepassten Tests: [abschliessender Nachbesserungsbericht](../Nachbesserung-Inkrement-1-abschliessend.md) §3.

## 6. Fortsetzung: Inkrement 2.1 (Fragebogenmanagement, 2026-12-11)

Branch `feature/inkrement-2.1-fragebogen`: **155 Testfälle, alle bestanden.**

| Suite | Anzahl |
|---|---|
| Backend Unit + Architektur | 38 |
| Backend Integration | 99 |
| Frontend | 7 |
| End-to-End | 11 |

- Berechtigungsmatrix: 760 Prüfungen ohne Abweichung.
- Endpunktabdeckung: 50 Endpunkte ohne Befund.

Details: [Inkrementbericht 2.1](../Inkrement-2.1-Bericht.md) §3.
