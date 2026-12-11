# ADR-0007: Modularer Monolith mit Paketmodulen

- **Status:** angenommen
- **Datum:** 2026-12-11

## Entscheid

Das Backend ist ein einziges Maven-Modul. Es ist in fachliche Pakete gegliedert: `common`, `org`, `iam`, `audit`, `web`, `devdata`.

ArchUnit-Tests erzwingen die Grenzen:

- Controller greifen nicht direkt auf die Datenbank zu.
- SQL steht nur in Repositories und im Audit-Dienst.
- Die reine Domänenlogik ist frei von Spring- und JDBC-Abhängigkeiten. Dazu gehören `StructureSnapshot`, `GrantEvaluator` und `CanonicalJson`.
- Zwischen den Fachmodulen gibt es keine Zyklen. Controller sind davon ausgenommen.
- Der Programmcode enthält keine organisationsspezifischen Begriffe.

## Abweichung vom Konzept

Dok. 13 §5 sah «Maven-Module je Domäne» vor. Für Inkrement 1 genügt ein Modul mit Architekturtests.

Die Aufteilung in Maven-Module ist später ohne Änderung der Pakete möglich. Sie wird nötig, sobald der Offenlegungsdienst eine harte Trennung erfordert (Inkrement 3, geplantes Modul `disclosure`).
