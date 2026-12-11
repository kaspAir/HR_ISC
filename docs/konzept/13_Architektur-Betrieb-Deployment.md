# 13 – Architektur, Betrieb und Deployment (Jenkins)

Bezug: ARC-01…07, IAM-05/07, DS-06, NFR

## 1. Architekturentscheid: modularer Monolith

Ein deploybares Backend mit strikt getrennten Modulen (durch Architekturtests erzwungen) plus
Single-Page-Frontend. Begründung: kleines Team, einfacher Betrieb und Übergabe (ARC-05/07),
trotzdem klare Schnitte für eine spätere Auftrennung (z. B. Teilnahme-Komponente separat).

```
                ┌──────────────── Reverse Proxy (nginx/Caddy, TLS) ────────────────┐
                │   /t/*  (Teilnahme, ohne Login, kein Access-Log)   /app/*  /api/* │
                └──────────────┬──────────────────────────────────────┬───────────┘
                               │                                      │
                     ┌─────────▼──────────────────────────────────────▼──────────┐
                     │ TeamPulse Backend (Spring Boot)                            │
                     │  org │ iam │ questionnaire │ campaign │ collection          │
                     │  disclosure │ reporting │ export │ measures │ audit │ tenant │
                     └─────────┬───────────────────────────────┬─────────────────┘
                               │ JDBC (getrennte DB-Rollen)    │ OIDC
                     ┌─────────▼─────────┐            ┌────────▼────────┐
                     │ PostgreSQL 16     │            │ Keycloak (IdP)  │
                     └───────────────────┘            └─────────────────┘
```

**DB-Rollen:** `tp_collect` (nur Token prüfen/verbrauchen, Zähler erhöhen – kein SELECT auf Zähler),
`tp_disclosure` (SELECT Zähler, INSERT Register), `tp_app` (übrige Tabellen, kein Zugriff auf Zähler),
`tp_migrate` (nur Migrationen). Das Backend nutzt je Modul den passenden Datenquellen-Pool.

## 2. Technologievorschlag

> **Entscheid E-22 (PO, v0.2):** Java 21, Spring Boot, PostgreSQL, React und TypeScript; nur
> unterstützte, sicherheitsgepflegte Versionen. Konkrete Versionen: [ADR-0002](../adr/0002-technologie-und-versionen.md).

| Schicht | Vorschlag | Alternative |
|---|---|---|
| Backend | Java 21 LTS, Spring Boot 3, Spring Security (OIDC), Spring Modulith | Kotlin; .NET 8 |
| Persistenz | PostgreSQL 16, Flyway, jOOQ oder JPA | – |
| Frontend | TypeScript, React, Vite, barrierearme Komponentenbibliothek, eigene SVG-Diagramme | Angular |
| IdP | Keycloak (MVP), später zentraler OIDC-IdP | – |
| Container | OCI-Images (Dockerfile, Distroless/UBI-Basis), Docker Compose; später Helm | Podman |
| Build | Maven, npm; Jenkins Declarative Pipeline | – |

## 3. Jenkins-Pipeline (US-102)

```groovy
// Jenkinsfile (Skizze – wird nach Freigabe umgesetzt)
pipeline {
  agent { label 'docker' }
  options { timestamps(); disableConcurrentBuilds() }
  stages {
    stage('Checkout')        { steps { checkout scm } }
    stage('Build & Unit')    { steps { sh './mvnw -B verify -Punit' } }
    stage('Frontend')        { steps { sh 'npm ci && npm run lint && npm test && npm run build' } }
    stage('Integration')     { steps { sh './mvnw -B verify -Pintegration' } }   // Testcontainers
    stage('Datenschutz')     { steps { sh './mvnw -B verify -Pprivacy' } }       // Angreifer-Simulator, Berechtigungsmatrix
    stage('Qualität/Security') {
      parallel {
        stage('SAST')        { steps { sh 'semgrep ci' } }
        stage('Dependencies'){ steps { sh './mvnw -B org.owasp:dependency-check-maven:check' } }
        stage('SBOM')        { steps { sh './mvnw -B cyclonedx:makeAggregateBom' } }
      }
    }
    stage('Image')           { steps { sh 'docker build -t $REGISTRY/teampulse:$GIT_COMMIT .' ; sh 'trivy image --exit-code 1 --severity HIGH,CRITICAL $REGISTRY/teampulse:$GIT_COMMIT' } }
    stage('Push')            { when { branch 'main' } steps { /* withCredentials(registry) */ sh 'docker push ...' } }
    stage('Deploy Test')     { when { branch 'main' } steps { /* ssh + docker compose pull/up, Smoke-Test */ } }
    stage('E2E auf Test')    { when { branch 'main' } steps { sh 'npx playwright test --config e2e/test.config.ts' } }
    stage('Freigabe Prod')   { when { branch 'main' } steps { input message: 'Produktion deployen?', submitter: 'release-managers' } }
    stage('Deploy Prod')     { when { branch 'main' } steps { /* Backup-Hook, Migration, Rollout, Smoke-Test */ } }
  }
  post { always { junit '**/target/*-reports/*.xml'; archiveArtifacts 'target/bom.*' } }
}
```

- Secrets ausschliesslich in Jenkins-Credentials bzw. auf dem Zielhost; nie im Repository.
- GitHub → Jenkins per Webhook (Multibranch-Pipeline); Pull Requests laufen bis «Image».
- Vor jedem Produktionsdeployment automatisches DB-Backup.

> **O-01 / E-23 / E-24 (PO, v0.2):** Jenkins, Registry und produktive Zielumgebung werden später
> entschieden. Die Pipeline liegt als Code vor (`Jenkinsfile`), die Registry ist über die Variable
> `REGISTRY` konfigurierbar, Deploy-Stufen sind ohne Konfiguration inaktiv. Die lokale Entwicklung
> hängt nicht von Jenkins ab (Docker Compose, ADR-0005).

## 4. Betrieb (ARC-05)

| Thema | Konzept |
|---|---|
| Installation | Docker Compose + `.env`-Vorlage; Erststart legt Mandant, Admin-Zuweisung und Keycloak-Realm an |
| Konfiguration | Umgebungsvariablen (technisch), Mandanteinstellungen in der App (fachlich) |
| Migration | Flyway, rückwärtskompatible Migrationen (expand/contract) |
| Backup | Nächtlich `pg_dump` verschlüsselt (age), Aufbewahrung 30 Tage (Annahme), Keycloak-Realm-Export; Zugriff protokolliert (T-19) |
| Wiederherstellung | Skript + dokumentierter Restore-Test je Release |
| Monitoring | Prometheus-Metriken, Health/Ready, strukturierte JSON-Logs ohne Teilnahmedaten |
| Logging Teilnahme | Reverse Proxy: Access-Log für `/t/` und `/api/participation` deaktiviert; App loggt dort nur Fehlerklassen |
| Updates | Monatliches Patchfenster, Dependabot/Renovate |
| Übergabe (ARC-07) | Repository, Pipeline als Code, Handbücher, ADRs, SBOM, Lizenzliste; Mandanten-Export (Struktur, Fragebogen, Kampagnen, Zähler, Register, Massnahmen) als versioniertes JSON |

## 5. Repository-Struktur (Vorschlag)

```
HR_ISC/
├─ README.md
├─ Jenkinsfile
├─ docs/  konzept/ · architektur/ (arc42, ADRs) · betrieb/ · datenschutz/
├─ backend/   (Maven-Module je Domäne)
├─ frontend/
├─ deploy/    compose/ · helm/ · keycloak/
└─ tools/     testdaten-generator/ · angreifer-simulator/
```

> **Änderung E-25 (PO, 2026-12-11):** Das Repository ist auf ausdrückliche Anweisung des PO öffentlich
> (https://github.com/kaspAir/HR_ISC). Es ist keine Lizenz vergeben; Eigentums- und Nutzungsrechte bleiben
> bis zur Klärung (O-07) vorbehalten. Es dürfen weiterhin keine Zugangsdaten und keine realen Daten eingecheckt werden.
>
> **Ursprünglicher Entscheid E-25 (PO, v0.2):** Repository bleibt privat. Keine öffentliche Lizenzierung oder
> Veröffentlichung ohne ausdrückliche Freigabe. Eigentums- und Nutzungsrechte sind vor einer
> späteren Weitergabe zu klären (offener Punkt O-07). Abhängigkeiten werden auf übergabefreundliche
> Lizenzen geprüft (SBOM).
