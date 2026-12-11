# ADR-0003: Zeitabhängiges Organisationsmodell (ORG-02…06, E-04, E-29)

- **Status:** angenommen
- **Datum:** 2026-12-11

## Kontext

Die Hierarchie ist beliebig tief und frei typisiert. Reorganisationen müssen historisiert sein. Spätere Auswertungen dürfen sich dadurch nicht unbemerkt verändern.

## Entscheid

1. `org_unit` enthält nur die stabile Identität. Alle Eigenschaften (Name, Typ, übergeordnete Einheit, Status, Grössenband) liegen in `org_unit_version` mit dem Gültigkeitsintervall `[valid_from, valid_to)`.
2. Ein **Exclusion-Constraint** (`btree_gist`) verhindert auf Datenbankebene überlappende Versionen derselben Einheit.
3. Änderungen werden nur **am Ende der Zeitachse** angehängt (E-29). Rückwirkende Einfügungen werden abgelehnt. Bei gleichem Stichtag wird die Tagesversion ersetzt; der Vorher-Zustand steht im Audit-Protokoll.
4. Nach jeder Änderung wird die Struktur **an jedem Änderungsstichtag ab dem Wirkungsdatum** geprüft:
   - keine Zyklen
   - übergeordnete Einheit vorhanden
   - keine aktive Einheit unter einer archivierten Einheit
   - gleiche Hierarchie

   Damit sind auch künftig datierte Änderungen abgedeckt. Strukturänderungen eines Mandanten werden mit einem Advisory-Lock serialisiert.
5. Archivieren erzeugt eine neue Version mit Status `ARCHIVED`. Es wird nichts gelöscht.
6. `hierarchy_id` an Einheit und Version bereitet parallele Hierarchien vor (E-04). Im MVP gibt es je Mandant genau eine Standardhierarchie.
7. Strukturabfragen laden den Schnappschuss eines Stichtags in den Speicher (`StructureSnapshot`, reine Logik).

## Konsequenzen

- Das Modell ist einfach und gut testbar. Zyklen und unzulässige Zustände sind ausgeschlossen; Property- und Integrationstests belegen das.
- **Abweichung vom Konzept:** Die in Dok. 01 skizzierte Closure-Tabelle wird noch nicht umgesetzt. Für die erwartete Grösse (bis ca. 5 000 Einheiten) genügt der Schnappschuss je Anfrage. Ab Inkrement 3 (Auswertungen) wird die Performance gemessen; bei Bedarf kommen ein Cache oder die Closure-Tabelle dazu.
- Korrekturen in der Vergangenheit (z. B. ein falsch erfasster Stichtag) sind in Inkrement 1 nicht möglich. Ein kontrolliertes Korrekturverfahren mit Vier-Augen-Prinzip ist als Backlog-Eintrag vorgesehen.
