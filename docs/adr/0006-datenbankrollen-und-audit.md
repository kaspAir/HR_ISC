# ADR-0006: Datenbankrollen, Mandantenbezug und Audit-Kette (IAM-09, ARC-02, Dok. 13 §1)

- **Status:** angenommen
- **Datum:** 2026-12-11

## Entscheid

- **Rollentrennung in der Datenbank:**
  - `tp_owner` ist Eigentümer und führt die Migrationen aus (Flyway).
  - `tp_app` ist die Laufzeitrolle und hat nur DML-Rechte:
    - kein `DELETE` auf Versionen
    - auf `audit_event` nur Lesen und Einfügen
    - `tenant` und `hierarchy` nur lesend
- **Mandantenbezug:** Jede fachliche Tabelle hat `tenant_id`, und jede Abfrage filtert danach. Ein Architekturtest und ein Integrationstest mit einem zweiten Mandanten prüfen das.
- **Audit-Kette:**
  - `hash = SHA-256(prev_hash ‖ Mandant ‖ Zeit ‖ Akteur ‖ Aktion ‖ Objekt ‖ kanonisches JSON)`.
  - Trigger verhindern `UPDATE`, `DELETE` und `TRUNCATE`.
  - Kettenprüfung und Kettenkopf sind per API abrufbar, als Vorbereitung für die externe Verankerung (E-08; die Ablage ist noch offen).
  - Das Protokoll enthält ausschliesslich administrative Handlungen.

## Konsequenzen

- Ein kompromittierter Anwendungsprozess kann weder das Schema ändern noch Audit-Einträge manipulieren.
- Ein Datenbank-Superuser kann Trigger deaktivieren. Eine einzelne Manipulation erkennt die Kettenprüfung. Eine vollständige Neuberechnung der Kette bleibt jedoch unerkannt, solange der Kettenkopf nicht extern verankert ist (E-08). Das ist ein Restrisiko.
