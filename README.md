# TeamPulse

TeamPulse führt anonyme Team-Pulsbefragungen durch und dient als skalierbares Führungs- und Organisationsentwicklungsinstrument. Die Anwendung ist organisationsneutral, kann selbst gehostet werden und erzwingt den Anonymitätsschutz serverseitig.

> **Status:** Inkrement 1 «Technische Basis und Organisationsmanagement» ist **abgenommen** (Tag `v0.1.0`).
> Inkrement 2 ist in die Teilinkremente 2.1–2.4 aufgeteilt; 2.1 «Fragebogenmanagement» ist in Umsetzung
> (Branch `feature/inkrement-2.1-fragebogen`). Planung: [Dokument 17](docs/konzept/17_Inkrementplanung.md).
> **Freigabe:** nur für Entwicklung und Test mit **synthetischen Daten**. Für produktive Mitarbeiterbefragungen gibt es keine Freigabe (O-02, O-03).

## Schnellstart (nur Docker nötig)

PowerShell:

```powershell
.\tools\setup-env.ps1
```

```powershell
docker compose up -d --build
```

Danach http://localhost:8480 öffnen und sich als `admin` anmelden. Das Passwort hat `setup-env` ausgegeben (`TP_DEV_USER_PASSWORD` in `.env`).

Weitere Anleitungen:
- [Installation und Betrieb](docs/betrieb/Installation-und-Betrieb.md)
- [Entwicklung](docs/entwicklung/Entwicklung.md)
- [Tests](docs/test/Testanleitung.md)

## Inkrement 2.1 – Fragebogenmanagement (Review ausstehend)

- [Inkrementbericht 2.1](docs/Inkrement-2.1-Bericht.md) · [ADR-0010](docs/adr/0010-fragebogenmodell-und-versionierung.md)

## Inkrement 1 (abgenommen, `v0.1.0`)

- [Inkrementbericht (Zusammenfassung für den PO)](docs/Inkrement-1-Bericht.md)
- [Nachbesserung B-001…B-003](docs/Nachbesserung-Inkrement-1.md) · [Beurteilung Zwischenreview](docs/Beurteilung-Zwischenreview-Inkrement-1.md) · [Abschliessende Nachbesserung N-1…N-7](docs/Nachbesserung-Inkrement-1-abschliessend.md)
- [Testbericht mit tatsächlichen Ergebnissen](docs/test/Testbericht-Inkrement-1.md)
- [Architekturentscheidungen (ADR)](docs/adr/)
- [Screenshots](docs/screenshots/)

## Konzept (v0.2)

| Nr. | Dokument | Lieferobjekt |
|---|---|---|
| 00 | [Übersicht und Lesehilfe](docs/konzept/00_Uebersicht.md) | – |
| 01 | [Organisations- und Datenmodell](docs/konzept/01_Organisations-und-Datenmodell.md) | 1 |
| 02 | [Rollen- und Berechtigungskonzept](docs/konzept/02_Rollen-und-Berechtigungen.md) | 2 |
| 03 | [Organisationsweite Umfragekampagnen](docs/konzept/03_Umfragekampagnen.md) | 3 |
| 04 | [Fragebogenvererbung und Versionierung](docs/konzept/04_Fragebogen-Vererbung-Versionierung.md) | 4 |
| 05 | [Aggregationskonzept](docs/konzept/05_Aggregationskonzept.md) | 5 |
| 06 | [Bedrohungsanalyse](docs/konzept/06_Bedrohungsanalyse.md) | 6 |
| 07 | [Unterdrückungs- und Offenlegungskonzept](docs/konzept/07_Unterdrueckungskonzept.md) | 7 |
| 08 | [Benutzeroberflächen](docs/konzept/08_Benutzeroberflaechen.md) | 8 |
| 09 | [Product Backlog](docs/konzept/09_Product-Backlog.md) | 9 |
| 10 | [MVP-Abgrenzung](docs/konzept/10_MVP-Abgrenzung.md) | 10 |
| 11 | [Akzeptanzkriterien](docs/konzept/11_Akzeptanzkriterien.md) | 11 |
| 12 | [Teststrategie](docs/konzept/12_Teststrategie.md) | 12 |
| 13 | [Architektur, Betrieb, Deployment](docs/konzept/13_Architektur-Betrieb-Deployment.md) | ARC |
| 14 | [Register: Entscheidungen, Annahmen, Restrisiken](docs/konzept/14_Register-Entscheidungen-Annahmen-Risiken.md) | Querschnitt |
| 15 | [Rückverfolgbarkeit](docs/konzept/15_Rueckverfolgbarkeit.md) | Querschnitt |
| 16 | [Vertiefte Offenlegungsanalyse](docs/konzept/16_Vertiefte-Offenlegungsanalyse.md) | Review Ziff. 4 |
| 17 | [Inkrementplanung](docs/konzept/17_Inkrementplanung.md) | Review Ziff. 6 |

## Repository

- Lokal: `C:\Projekte\HR_ISC`
- GitHub: https://github.com/kaspAir/HR_ISC (**öffentlich** gemäss PO-Anweisung vom 2026-12-11, E-25; keine Lizenz vergeben, Rechte vorbehalten)
- Pipeline: [`Jenkinsfile`](Jenkinsfile). Die Jenkins-Instanz, die Registry und die Zielumgebung sind noch offen (O-01).
