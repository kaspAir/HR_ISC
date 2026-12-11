# Installation und Betrieb – lokale Entwicklungs- und Testumgebung (Inkrement 1)

> Diese Anleitung beschreibt die **lokale** Umgebung für Entwicklung und Test mit synthetischen Daten.
> Für produktive Befragungen gibt es noch keine Freigabe (offene Punkte O-02 und O-03). Auch die
> produktive Zielumgebung ist noch nicht entschieden (E-23).

## 1. Voraussetzungen

| Was | Version | Bemerkung |
|---|---|---|
| Docker (Desktop oder Engine) mit Compose v2 | getestet mit Docker 29.6, Compose 5.3 | einzige Voraussetzung |
| Freier Port | 8480 (lokal) | änderbar über `TP_HTTP_PORT` und `TP_PUBLIC_URL` in `.env` |
| Arbeitsspeicher | ≥ 4 GB für Docker | Keycloak, PostgreSQL, Backend |

JDK, Maven, Node.js und Jenkins werden **nicht** benötigt (ADR-0005).

## 2. Erstinstallation

PowerShell (Windows):

```powershell
cd C:\Projekte\HR_ISC
```

```powershell
.\tools\setup-env.ps1
```

```powershell
docker compose up -d --build
```

Bash (Linux/macOS/Git Bash):

```bash
cd HR_ISC
bash tools/setup-env.sh
docker compose up -d --build
```

- `setup-env` erzeugt die Datei `.env` mit zufälligen Passwörtern und gibt das **Passwort der synthetischen Entwicklungsbenutzer** aus. Die Datei wird nie eingecheckt.
- Der erste Build dauert einige Minuten (Maven- und npm-Abhängigkeiten).
- Danach ist die Anwendung unter **http://localhost:8480** erreichbar.

Status prüfen:

```powershell
docker compose ps
```

Alle vier Dienste (`db`, `keycloak`, `backend`, `web`) müssen `healthy` bzw. `running` melden.

## 3. Anmeldung

Alle Benutzer verwenden das Passwort aus `.env` (`TP_DEV_USER_PASSWORD`).

| Benutzername | Rolle (synthetisch) | Geltungsbereich |
|---|---|---|
| `admin` | Organisationsadministration + Revision (Bootstrap) | gesamter Mandant |
| `orgadmin.entwicklung` | Organisationsadministration | Bereich Entwicklung, vererbt |
| `fuehrung.zahlungsverkehr` | Führungsperson | VS Zahlungsverkehr, vererbt |
| `fuehrung.entwicklung` | Führungsperson | Bereich Entwicklung, vererbt |
| `teamleitung.atlas` | Teamleitung | Team Atlas |
| `tokenverteilung.betrieb` | Token-Verteilung | Bereich Betrieb, vererbt |
| `kampagnen` | Kampagnenverantwortung | Organisation, vererbt |
| `datenschutz` | Datenschutzverantwortung | gesamter Mandant |
| `revision` | Revision | gesamter Mandant |
| `technik` | Technische Administration (ohne Fachzugriff) | gesamter Mandant |
| `benutzerverwaltung` | Benutzeradministration (Konten, ohne Rollenvergabe) | gesamter Mandant |
| `fragebogen.kern`, `fragebogen.kern2` | Fragebogenverantwortung Kern (zwei Personen für das Vier-Augen-Prinzip) | gesamter Mandant |

Keycloak-Administrationskonsole: http://localhost:8480/auth/admin. Benutzer `kcadmin`, Passwort `KC_ADMIN_PASSWORD` aus `.env`.

## 4. Konfiguration

| Variable | Wirkung |
|---|---|
| `TP_HTTP_PORT`, `TP_PUBLIC_URL` | Port bzw. öffentliche URL. Beide müssen zusammenpassen. Issuer und Redirect-URIs werden daraus abgeleitet. |
| `TP_OIDC_ISSUER`, `TP_OIDC_JWKS_URI`, `TP_OIDC_AUDIENCE` | Identity Provider des Backends. Werden in `compose.yaml` gesetzt; ein IdP-Wechsel erfolgt ohne Neubuild (IAM-07). |
| `TP_OIDC_AUTHORITY`, `TP_OIDC_CLIENT_ID` | Identity Provider des Frontends. Werden beim Containerstart in `config.json` geschrieben. |
| `TP_BOOTSTRAP_ADMIN` | Erste Organisationsadministration. Wirkt nur, solange niemand die Rolle `ORG_ADMIN` hält. |
| `TP_ENVIRONMENT` | `production` (Standard) oder `development`. Lokal: `development`. |
| `TP_BINDING_MODE` | `SUBJECT` (Standard), `VERIFIED_EMAIL` oder `USERNAME_DEV` (nur `development`). Unzulässige Kombinationen verhindern den Start (E-28). |
| `TP_TRUSTED_ISSUERS` | Für `VERIFIED_EMAIL` anerkannte Aussteller (kommagetrennt; leer = konfigurierter Aussteller). |
| `TP_BOOTSTRAP_ADMIN_ISSUER`, `TP_BOOTSTRAP_ADMIN_SUBJECT`, `TP_BOOTSTRAP_ADMIN_EMAIL` | Identität der Bootstrap-Administration in den Modi `SUBJECT` bzw. `VERIFIED_EMAIL`. |
| `TP_LOOKUP_LIMIT_PER_HOUR` | Abfragebegrenzung der exakten Benutzersuche (Standard 30). |
| `TP_DEV_SEED_FILE` | Synthetische Testdaten. Werden nur geladen, solange keine Struktur existiert. **In produktiven Umgebungen nicht setzen.** |
| Mandanteinstellung `sod.tokenIssueVsResult` | SoD-5 (Standard `true`). In Inkrement 1 nur per Datenbank änderbar. |

Organisationsspezifische Inhalte (Einheitstypen, Struktur, Benutzer) sind **Daten**, keine Konfiguration im Code (ARC-01).

## 5. Datenmigration

- Migrationen liegen unter `backend/src/main/resources/db/migration`. Flyway führt sie beim Start automatisch aus, mit der Eigentümerrolle `tp_owner`.
- Zur Laufzeit verbindet sich die Anwendung mit der Rolle `tp_app` (nur DML, ADR-0006).
- Migrationen werden nie nachträglich geändert; Änderungen erfolgen über neue Versionen.

## 6. Backup und Wiederherstellung (lokal)

Sicherung:

```powershell
docker compose exec -T db pg_dump -U postgres -d teampulse -Fc -f /tmp/teampulse.dump
```

```powershell
docker compose cp db:/tmp/teampulse.dump .\teampulse.dump
```

Wiederherstellung in eine leere Umgebung:

```powershell
docker compose cp .\teampulse.dump db:/tmp/teampulse.dump
```

```powershell
docker compose exec -T db pg_restore -U postgres -d teampulse --clean --if-exists /tmp/teampulse.dump
```

Danach unter «Audit-Protokoll → Kette prüfen» die Integrität der Audit-Kette bestätigen.

Keycloak (Realm, Benutzer) liegt in der separaten Datenbank `keycloak`. Gesichert wird sie analog mit `-d keycloak`.

> **Hinweis:** Das Konzept zur Konsistenz des Freigaberegisters nach einem Restore (E-27, Dok. 16 §4) betrifft erst die Auswertungen ab Inkrement 3. Ein automatisierter Restore-Test (AK-ARC-4) ist für Inkrement 5 geplant.

## 7. Zurücksetzen und Aufräumen

```powershell
docker compose down -v
```

Dieser Befehl löscht **alle** lokalen Daten der Umgebung, also die Datenbank-Volumes. Beim nächsten `up` werden der Bootstrap-Admin und die synthetischen Daten neu angelegt.

## 8. Protokolle

```powershell
docker compose logs -f backend
```

Logs enthalten keine Zugangsdaten. Teilnahmedaten gibt es in Inkrement 1 noch nicht.
