# Entwicklungsanleitung

## Repository-Struktur

```
HR_ISC/
├─ README.md                  Einstieg
├─ compose.yaml               lokale Umgebung (db, keycloak, backend, web)
├─ Jenkinsfile                Pipeline als Code (Push/Deploy vorbereitet, inaktiv)
├─ .env.example               Vorlage; echte .env wird erzeugt und nie eingecheckt
├─ backend/                   Java 21, Spring Boot 4.2
│  ├─ src/main/java/org/teampulse/
│  │  ├─ common/              Mandant, Uhr, Fehler, StructureSnapshot (reine Logik)
│  │  ├─ org/                 Organisationsmodell: Typen, Einheiten, Versionen
│  │  ├─ iam/                 Rechtekatalog, Rollen, Zuweisungen, Autorisierung, SoD
│  │  ├─ audit/               Hash-verkettetes Audit-Protokoll
│  │  ├─ web/                 Security, Fehlerbehandlung, Default-Deny-Aspekt
│  │  └─ devdata/             Lader für synthetische Testdaten
│  ├─ src/main/resources/db/migration/   Flyway-Migrationen
│  └─ src/test/java/…         Unit-, Architektur- (arch) und Integrationstests (it, *IT)
├─ frontend/                  React 19 + TypeScript, Vite
│  ├─ src/pages/              Organisation, Einheitstypen, Benutzer, Rollen, Audit
│  └─ deploy/                 nginx-Konfiguration, Laufzeitkonfiguration
├─ deploy/                    PostgreSQL-Init, Keycloak-Realm (Platzhalter)
├─ testdaten/                 synthetischer Datensatz (keine realen Personen)
├─ tools/                     setup-env, test, e2e; Playwright-Projekt
└─ docs/                      konzept, adr, betrieb, entwicklung, test, screenshots
```

## Arbeitsweise

- **Backend ändern:** Code anpassen, danach `bash tools/test.sh` ausführen. Um nur das Backend schnell zu prüfen, siehe die Testanleitung. Mit `docker compose up -d --build backend` startet die geänderte Version in der lokalen Umgebung.
- **Frontend ändern:** Am schnellsten mit dem Vite-Entwicklungsserver. Er leitet `/api` und `/auth` an die laufende Umgebung (Port 8480) weiter:

  ```powershell
  docker run --rm -it -p 5173:5173 -v ${PWD}/frontend:/app -w /app node:24-alpine sh -c "npm ci && npx vite --host"
  ```

  Für Anmeldungen über den Entwicklungsserver müsste `http://localhost:5173/*` zusätzlich als Redirect-URI im Realm eingetragen sein. Einfacher ist `docker compose up -d --build web`.
- **Neue Datenbankänderung:** neue Datei `V<n>__beschreibung.sql`. Neue Tabellen erhalten `tenant_id`, und die Rechte für `tp_app` werden explizit vergeben.
- **Neuer Endpunkt:**
  - Der Controller ruft einen Service auf. Der Service prüft zuerst über `AuthorizationService.require…` und schreibt dann in einer Transaktion. Fehlt die Prüfung, blockiert der Aspekt die Antwort.
  - Öffentliche Endpunkte nur unter `/api/public/**` und mit `@PublicEndpoint`.
  - Der neue Endpunkt wird in den Berechtigungsmatrix-Test (`PermissionMatrixIT`) aufgenommen.
- **Keine organisationsspezifischen Begriffe im Code.** Der Architekturtest prüft eine Liste verbotener Begriffe. Bezeichnungen gehören in Daten oder Konfiguration.
- **Keine Zugangsdaten im Repository.** Passwörter kommen aus `.env` bzw. dem Secret-Store der Pipeline. Der Secret-Scan (gitleaks) läuft in der Pipeline.

## Konventionen

- Sprache für Fachbegriffe, Meldungen und Dokumentation: Deutsch (Schweiz, «ss» statt «ß»). Code-Bezeichner auf Englisch.
- Fehlerantworten der API: `{code, message}`. Der `code` ist stabil, die `message` richtet sich an Menschen.
- Datumswerte sind fachliche Stichtage (`LocalDate`, Zeitzone Europe/Zurich). Gültigkeitsintervalle sind halboffen `[von, bis)`.
