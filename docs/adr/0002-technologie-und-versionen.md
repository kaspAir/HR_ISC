# ADR-0002: Technologie und Versionen (E-22)

- **Status:** angenommen
- **Datum:** 2026-12-11

## Kontext

Der PO hat Java 21, Spring Boot, PostgreSQL, React und TypeScript genehmigt. Zu verwenden sind unterstützte und sicherheitsgepflegte Versionen.

## Entscheid (Stand Inkrement 1)

| Komponente | Version | Begründung |
|---|---|---|
| Java (Temurin) | 21 LTS | Vorgabe; LTS |
| Spring Boot | 4.2.0 | aktuelle Hauptlinie mit OSS-Support |
| PostgreSQL | 18 (alpine) | aktuelle Hauptversion |
| Flyway | über Spring Boot verwaltet | versionierte Migrationen |
| Keycloak | 26.8.2 | OIDC-IdP, Open Source, selbst hostbar (E-07) |
| React | 19.3 | Vorgabe |
| TypeScript | 6.0 | letzte Linie mit klassischem `tsc`; 7.x (nativer Compiler) nach Stabilisierung prüfen |
| Vite / Vitest | 8.4 / 5.1 | Build und Unit-Tests |
| oidc-client-ts | 3.5 | OIDC Authorization Code Flow mit PKCE im Browser |
| Node.js (nur Build) | 24 LTS | Build-Container |
| nginx | 1.29 (alpine) | Auslieferung und Reverse Proxy |
| Testcontainers / ArchUnit | 2.0.5 / 1.5.1 | Integrations- und Architekturtests |
| Playwright | 1.66 | End-to-End-Tests und Screenshots |

## Konsequenzen

- Spring Boot 4 verwendet Jackson 3 (`tools.jackson.*`). Fehlen dort primitive Felder in einer Anfrage, führt das standardmässig zu einem Fehler. DTOs verwenden deshalb Wrapper-Typen für optionale Felder.
- Aktualisierungen erfolgen über regelmässige Abhängigkeitspflege. Renovate oder Dependabot wird eingerichtet, sobald das Repository-Hosting geklärt ist.
