# ADR-0005: Lokale Umgebung und Build ausschliesslich über Docker (O-01, E-23, E-24)

- **Status:** angenommen
- **Datum:** 2026-12-11

## Kontext

Die lokale Entwicklung darf nicht von einer externen Jenkins-Instanz abhängen. Auf dem Entwicklungsrechner ist nur Docker vorausgesetzt, also kein JDK und kein lauffähiges Node.

## Entscheid

- **Build und Tests** laufen in offiziellen Containern: `maven:3.9-eclipse-temurin-21`, `node:24-alpine` und Playwright. Gestartet werden sie über `tools/test.sh` und `tools/e2e.sh`. Testcontainers nutzt den Docker-Socket des Hosts.
- **Lokale Umgebung:** `compose.yaml` mit den Diensten `db`, `keycloak`, `backend` und `web`.
  - `web` (nginx) ist der **einzige Eingangspunkt**: Oberfläche unter `/`, API unter `/api`, IdP unter `/auth`.
  - Der Dienst ist nur an `127.0.0.1` gebunden, Standardport **8480**. Port 8080 ist auf Entwicklungsrechnern häufig belegt.
  - nginx lauscht intern auf demselben Port wie extern. Dadurch sind Issuer- und Redirect-URLs auch für Playwright im selben Netzwerk-Namensraum gültig.
- **Zugangsdaten:** `.env` wird lokal mit Zufallswerten erzeugt (`tools/setup-env.*`) und ist in `.gitignore` eingetragen. Die Realm-Datei enthält nur Platzhalter.
- **Jenkins:** Das `Jenkinsfile` liegt als Code vor. Push und Deploy bleiben inaktiv, solange `TP_REGISTRY` bzw. `DEPLOY_TARGET` nicht gesetzt sind (E-24, E-23).

## Konsequenzen

- Builds sind auf jedem Rechner mit Docker reproduzierbar. Pipeline und lokaler Ablauf sind identisch.
- Keycloak läuft lokal im Modus `start-dev`. Für den Produktivbetrieb sind `start` mit TLS und ein gehärteter Realm nötig (offen).
- Ryuk, der Aufräumdienst von Testcontainers, ist im Build-Container deaktiviert. Nach abgebrochenen Läufen können Testcontainer zurückbleiben (prüfen mit `docker ps`).
