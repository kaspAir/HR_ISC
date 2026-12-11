# Inkrementbericht 1 – Technische Basis und Organisationsmanagement

**Datum:** 2026-12-11 · **Status:** zur Abnahme durch den Product Owner
**Freigabeumfang:** Entwicklung und Test mit synthetischen Daten (keine produktive Nutzung)
**Commits:**
- `eef1a57` Konzept v0.2 (Umsetzung Review)
- `9f5af80` Implementierung Inkrement 1
- Folgecommit mit Bericht und Bereinigung (siehe §7)

## 1. Implementierte Funktionen

**Konzept (Umfang Ziffer 1):**
- Dokumente 00–15 gemäss Review aktualisiert.
- Neu sind Dok. 16 (vertiefte Offenlegungsanalyse: Einstimmigkeit, ganzzahlige Inferenz, Kennzahl-Kombination, Sperrstatus, Teilnahmedifferenzen, Sybil, WAL/Backups, Historie, Exporte, Register nach Restore) und Dok. 17 (Inkrementplanung).
- Die Garantie P4 ist auf das lineare Angreifermodell beschränkt.
- Regel H (E-19), E-26 und E-27 liegen zur Entscheidung vor.

**Organisationsmanagement (ORG-01…05, Grundlage ORG-06):**
- Einheitstypen sind frei konfigurierbar, mit Bezeichnungen in DE/FR/IT/EN und dem Merkmal «kann Befragungseinheit sein».
- Einheiten in beliebiger Tiefe können angelegt, bearbeitet, verschoben und archiviert werden – jeweils **mit Stichtag und Begründung**.
- Die vollständige Versionshistorie ist abrufbar, ebenso eine Strukturansicht zu jedem Stichtag.
- Verhindert werden:
  - Zyklen, auch durch künftig datierte Änderungen
  - Selbstbezug und fehlende übergeordnete Einheiten
  - aktive Einheiten unter archivierten Einheiten
  - rückwirkende Änderungen
  - überlappende Versionen (zusätzlich durch einen Constraint in der Datenbank)
- Grössenbänder werden ohne Personendaten geführt.
- Parallele Hierarchien sind im Datenmodell vorbereitet (E-04).

**Benutzer und Berechtigungen (IAM-01…07, IAM-09):**
- Anmeldung über OIDC mit Keycloak (PKCE). Administrative Konten werden vorab erfasst und beim ersten Login an die Identität gebunden. Konten lassen sich deaktivieren.
- Ein fester Rechtekatalog (18 Rechte) und 9 organisationsneutrale Rollenvorlagen. Rollen sind konfigurierbar.
- Zuweisungen gelten mit Geltungsbereich (Einheit oder Mandant), **Vererbung** und Gültigkeit. Ein Benutzer kann mehrere Zuweisungen haben.
- Die serverseitige Prüfung erfolgt zentral mit Default-Deny. Zusätzlich blockiert ein Sicherheitsnetz Endpunkte ohne Prüfung. Verweigerungen sind einheitlich (403).
- Unvereinbarkeiten:
  - **SoD-1:** Technik und Ergebniszugriff
  - **SoD-2:** Datenschutzkonfiguration und Ergebniszugriff
  - **SoD-3:** keine Selbstzuweisung, keine Rechteausweitung, keine Änderung selbst gehaltener Rollen
  - **SoD-5:** Token-Ausgabe und Ergebniszugriff (E-05), standardmässig aktiv
  - Ein SoD-Bericht zeigt bestehende Konflikte.
- Ein hash-verkettetes, unveränderliches Audit-Protokoll mit Kettenprüfung. Der Kettenkopf ist für die externe Verankerung abrufbar (E-08 vorbereitet).

**Technische Basis:**
- Backend: Java 21 und Spring Boot 4.2. PostgreSQL 18 mit Flyway; Migrations- und Laufzeitrolle sind getrennt.
- Mandantenbezug in allen Tabellen.
- Frontend: React 19 und TypeScript.
- Docker Compose mit einem einzigen Eingangspunkt (Port 8480).
- Synthetische Testdaten: 3 Bereiche, 4 Value Streams, 13 Teams (davon 3 mit 1–4 Personen) und 9 Funktionskonten.
- Jenkinsfile als Code. Push und Deploy sind vorbereitet und inaktiv.
- 7 ADRs sowie Installations-, Entwicklungs- und Testanleitung.

**Administrative Oberfläche:** Organisation (Baum, Details, Historie, Dialoge), Einheitstypen, Benutzer & Berechtigungen (inkl. SoD-Hinweisen), Rollen, Audit-Protokoll mit Kettenprüfung. Die Navigation richtet sich nach den eigenen Rechten.

## 2. Geänderte und neu erstellte Dateien

**Konzept v0.2 (`eef1a57`):**
- geändert: `README.md` sowie die Konzeptdokumente 00, 02, 03, 04, 06, 07, 09, 10, 11, 12, 13, 14, 15
- neu: `16_Vertiefte-Offenlegungsanalyse.md`, `17_Inkrementplanung.md`

**Implementierung (`9f5af80`, 120 Dateien):**

| Bereich | Dateien |
|---|---|
| Wurzel | `.editorconfig`, `.env.example`, `.gitattributes`, `.gitignore`, `Jenkinsfile`, `compose.yaml`, `README.md` (geändert) |
| Backend | `backend/pom.xml`, `Dockerfile`, `.dockerignore`, `application.yml`, Migrationen `V1__basisschema.sql`, `V2__standardmandant_und_rollenvorlagen.sql`; Java-Pakete `common` (9), `org` (3), `iam` (12), `audit` (4), `web` (5), `devdata` (1), Anwendungsklasse |
| Backend-Tests | `arch/ArchitectureTest`, `audit/AuditHashTest`, `common/StructureSnapshotTest`, `iam/GrantEvaluatorTest`, `it/` (AbstractIT, AuditAndDatabaseIT, AuthorizationIT, EnforcementAndSeedIT, IamRulesIT, OrgStructureIT, PermissionMatrixIT, UncheckedTestController), `db-test-init.sql` |
| Frontend | `package.json`, `package-lock.json`, `tsconfig.json`, `vite.config.ts`, `index.html`, `Dockerfile`, `.dockerignore`, `public/config.json`, `deploy/nginx.conf.template`, `deploy/40-runtime-config.sh`, `src/` (App, api, auth, main, model, model.test, ui, styles, `pages/` Structure, Types, Users, Roles, Audit) |
| Betrieb/Deploy | `deploy/postgres/01-init.sh`, `deploy/keycloak/teampulse-realm.json` |
| Testdaten/Werkzeuge | `testdaten/synthetische-organisation.json`, `tools/setup-env.ps1`, `tools/setup-env.sh`, `tools/test.sh`, `tools/e2e.sh`, `tools/e2e/` (Playwright-Projekt) |
| Dokumentation | `docs/adr/0001…0007`, `docs/betrieb/Installation-und-Betrieb.md`, `docs/entwicklung/Entwicklung.md`, `docs/test/Testanleitung.md`, `docs/screenshots/01…13` |

**Folgecommit:**
- neu: `docs/test/Testbericht-Inkrement-1.md`, `docs/Inkrement-1-Bericht.md`
- entfernt: versehentlich eingecheckte Datei `d -W…` (Inhalt: eine Skriptzeile, keine Daten) und `frontend/tsconfig.tsbuildinfo` (Build-Artefakt, nun in `.gitignore`)

## 3. Lokaler Start

```powershell
cd C:\Projekte\HR_ISC
```

```powershell
.\tools\setup-env.ps1
```

```powershell
docker compose up -d --build
```

Danach http://localhost:8480 öffnen und sich als `admin` (oder einer der synthetischen Benutzer) anmelden. Das Passwort steht als `TP_DEV_USER_PASSWORD` in `.env`.

Details: [Installation und Betrieb](betrieb/Installation-und-Betrieb.md).

## 4. Tests und tatsächliche Ergebnisse

Siehe [Testbericht](test/Testbericht-Inkrement-1.md). Kurzfassung:
- **78 automatisierte Testfälle, alle bestanden:** 67 Backend (14 Unit, 8 Architektur, 45 Integration), 7 Frontend und 4 End-to-End.
- **Berechtigungsmatrix:** 504 Prüfungen ohne Abweichung vom unabhängigen Orakel.
- Secret-Scan ohne Befund; `npm audit` ohne Befund.

## 5. Offene Punkte, Abweichungen und bekannte Einschränkungen

| Nr. | Punkt | Art | Behandlung |
|---|---|---|---|
| 1 | Das Jenkinsfile wurde nicht in einem echten Jenkins ausgeführt (O-01). | Einschränkung | Validierung, sobald eine Instanz bereitsteht |
| 2 | MFA ist im Entwicklungs-Realm nicht erzwungen (R-15); Keycloak läuft im Modus `start-dev` ohne TLS. | Einschränkung | Vor produktiver Nutzung |
| 3 | Das SoD-5-Ausnahmeverfahren (US-310) fehlt; die Einstellung ist nur per Datenbank änderbar. | offen | Inkrement 4 |
| 4 | Ausdrückliche historische Zuweisungen (E-06, US-311) fehlen. | offen | Inkrement 3 (benötigt Kampagnen-Schnappschüsse) |
| 5 | Rückwirkende Strukturkorrekturen sind nicht möglich (E-29); bei gleichem Stichtag wird die Tagesversion ersetzt. | Abweichung/Entscheid | PO-Bestätigung E-28/E-29 erbeten; Korrekturverfahren in den Backlog |
| 6 | Statt Closure-Tabelle wird je Anfrage ein Struktur-Schnappschuss geladen (ADR-0003). | Abweichung | Messung ab Inkrement 3 |
| 7 | Es gibt ein Maven-Modul statt Modulen je Domäne (ADR-0007). | Abweichung | Aufteilung mit dem Offenlegungsdienst |
| 8 | Die Audit-Kette ist noch nicht extern verankert (E-08). Ein Superuser kann die Kette vollständig neu berechnen, ohne dass das erkannt wird. | Restrisiko | Ablage entscheiden |
| 9 | Eingeschränkte Benutzer sehen künftig angelegte Einheiten erst ab deren Gültigkeitsbeginn, weil sich die Sichtbarkeit nach der heutigen Verantwortung richtet. | Einschränkung | akzeptabel; bei Bedarf anpassen |
| 10 | Die Oberfläche ist nur auf Deutsch (Typen bereits mehrsprachig). Barrierefreiheit, SAST, Dependency-Check und Lasttests fehlen noch. | offen | Inkrement 5 |
| 11 | Tokens liegen im `sessionStorage`. Die Alternative BFF/Session-Cookie ist vor der Produktivsetzung zu bewerten (ADR-0004). | offen | vor produktiver Nutzung |
| 12 | Der Standardport ist 8480 statt 8080, weil 8080 auf dem Entwicklungsrechner belegt ist. Er ist konfigurierbar. | Abweichung | – |
| 13 | Ryuk (Testcontainers) ist deaktiviert; nach abgebrochenen Läufen können Testcontainer zurückbleiben. | Einschränkung | – |
| 14 | Die Datumsfelder in den Screenshots zeigen das US-Format (Browser-Gebietsschema im Testcontainer). | kosmetisch | – |
| 15 | Push nach GitHub am 2026-12-11 erfolgt; Repository auf PO-Anweisung öffentlich (E-25 geändert), ohne Lizenz. | erledigt | Lizenz/Rechte: O-07 |

Weiterhin offene Entscheidungen aus dem Konzept: **E-19 (Regel H)**, **E-26** (verschlüsselter Eingangspuffer, berührt E-01), **E-27** (Freigabe-Journal), Ablage E-08/O-08, O-09.

## 6. Screenshots

Alle unter [`docs/screenshots`](screenshots/). Sie wurden durch den End-to-End-Test automatisch erzeugt.

| Datei | Inhalt |
|---|---|
| `01-anmeldung.png` | Startseite mit Hinweis «synthetische Daten» |
| `02-identity-provider.png` | Anmeldung über Keycloak |
| `03-organisation.png` | Strukturbaum mit Details |
| `04-verschieben-mit-stichtag.png` | Verschieben mit künftigem Stichtag und Begründung |
| `05-historie-nach-verschiebung.png` | Versionshistorie |
| `06-archivieren-abgelehnt.png` | Archivieren mit aktiven Untereinheiten abgelehnt |
| `07-einheitstypen.png` | Konfigurierbare Einheitstypen |
| `08-benutzer-zuweisungen.png` | Benutzer mit vererbter Zuweisung |
| `09-rechteausweitung-abgelehnt.png` | SoD-3: Rechteausweitung abgelehnt |
| `10-rollen.png` | Rollenvorlagen mit Rechten |
| `11-audit-protokoll.png` | Audit-Protokoll mit Kettenprüfung |
| `12-fuehrung-eingeschraenkte-sicht.png` | Führungsperson sieht nur den eigenen Value Stream, nur lesend |
| `13-technik-ohne-fachzugriff.png` | Technische Administration ohne Fachzugriff |

## 7. Commit-Referenz

- Implementierung: `9f5af80`
- Bericht und Bereinigung: Folgecommit auf `main` (siehe `git log`)
- Lokal: `C:\Projekte\HR_ISC`. Remote `https://github.com/kaspAir/HR_ISC` ist eingetragen, aber **noch nicht gepusht**.

## 8. Vorschlag für das nächste Realisierungsinkrement

**Inkrement 2 – Fragebogen, Kampagnen und Teilnahme (ohne Auswertung)**

1. Kern- und Zusatzfragebogen mit stabilen IDs, Versionen und Unveränderlichkeit nach Veröffentlichung. Effektiver Fragebogen je Befragungseinheit. Vergleichbarkeitserklärung mit Vier-Augen-Prinzip (E-11). Synthetische Beispielfragen (O-06).
2. Kampagnen mit Berichtsperiode und Geltungsbereich. Bei Veröffentlichung werden Struktur-Schnappschuss, Fragebogen, k, k_dist und Vorrangregel eingefroren. Dazu eine Datenschutz-Vorprüfung (Kleinstteams, Token-Obergrenze, Personenmerkmale).
3. Token-Erzeugung (nur Hash gespeichert) mit PDF/CSV-Ausgabe, nur mit `TOKEN_ISSUE` (SoD-5). Teilnahmeseite mit Transparenzinformationen und Token im URL-Fragment.
4. Abgabe **gemäss Entscheid E-26**. Empfohlen ist der verschlüsselte Eingangspuffer mit Verbuchung erst nach Abschluss. Während der Laufzeit gibt es keinerlei Anzeigen (E-09).
5. Parallel als technischer Spike: ein **Prototyp des Offenlegungsdienstes mit Angreifer-Simulator** (Zeilenraum, CP-SAT, Enumeration) und eine Simulation der Sperrraten mit Teams von 3–20 Personen. So lässt sich Regel H (E-19) vor Inkrement 3 mit Zahlen entscheiden.

**Voraussetzungen vom PO:**
- Entscheid E-26 (vor Punkt 4)
- Bestätigung, dass synthetische Beispielfragen genügen
- Rückmeldung zu E-28/E-29
