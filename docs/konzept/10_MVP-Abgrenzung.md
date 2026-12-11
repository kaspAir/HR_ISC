# 10 – Abgrenzung MVP und Ausbaustufen (v0.2)

## Leitgedanke

Das MVP dient der **initialen Nutzung durch eine fachliche Führungsperson mit mehreren Teams**.
Daten-, Berechtigungs- und Offenlegungsmodell sind aber bereits **vollständig organisationsfähig**.
Später kommen Bedienkomfort, Integrationen und Mandantenverwaltung hinzu, keine neuen Grundmodelle.
Alles, was die Anonymität betrifft, ist bereits im MVP vollständig enthalten.

**Freigabeumfang (Review v0.1):** Entwicklung und Test ausschliesslich mit synthetischen Daten.
Produktive Befragungen setzen O-02 (rechtliche Prüfungen) und O-03 (unabhängiges Review) voraus.

## Pflicht-Auswertungen im MVP (Review v0.1, Ziffer 3)

| Auswertung | Umsetzung |
|---|---|
| Einzelne Teams | Teamansicht |
| Beliebige hierarchische OE | Aggregation über den Kampagnen-Schnappschuss |
| Value Streams | Eine von zwei Varianten, beide über dasselbe Register geprüft. **Hierarchieebene:** Wenn die Linie der Value-Stream-Struktur folgt, ist der Value Stream ein OE-Typ. **Gespeicherte Gruppe:** Bei Matrixstruktur wird der Value Stream als gespeicherte Gruppe geführt. Parallele Hierarchien (E-04) folgen später. |
| Mehrere frei ausgewählte Teams, auch OE-übergreifend im Mandanten | Freie Auswertungsgruppen mit Datenschutzgenehmigung (E-21) |
| Gespeicherte, wiederkehrende Gruppen | Je Kampagne erneute Prüfung (Algorithmus B, Regel H) |
| Historische Entwicklungen auf allen zulässigen Ebenen | strukturtreue Zeitreihen für Teams, OE und Gruppen |

## Übersicht

| Thema | MVP (Stufe 1) | Stufe 2 «Organisation» | Stufe 3 «Übernahme/Skalierung» |
|---|---|---|---|
| Struktur | Beliebig tiefe Hierarchie, Versionierung, Verschieben, Archivieren, Schnappschuss, `hierarchy_id` vorbereitet | Lineage-Assistent, CSV-Import | Parallele Hierarchien (E-04), Sync aus HR-System (nur Struktur) |
| IAM | OIDC/Keycloak, Rollen/Scopes/Vererbung, SoD-1…3 und SoD-5 inkl. Ausnahmeverfahren, historische Zuweisungen (E-06), Audit-Kette mit exportierbarem Kettenkopf | Vier-Augen für Ergebnisrollen (SoD-4), IdP-Gruppen→Rollen | Zentraler IdP, Mandantenverwaltung |
| Fragebogen | Kern + Zusatz, Versionen, Unveränderlichkeit, Herkunftsmerkmal, Vergleichbarkeitserklärung mit Vier-Augen (E-11) | Fragenbibliothek | Austausch zwischen Mandanten |
| Kampagnen | Geltungsbereich, Berichtsperiode, Schnappschuss, Tokens, Transparenzseite, eingefrorene Parameter (k, k_dist, Vorrangregel) | Zusammengelegte Befragungseinheiten im Assistenten, Erinnerungen, Serienmail über Drittstelle | wiederkehrende Planung |
| Auswertung | Team, Hierarchie, Value Stream, freie und gespeicherte Gruppen, Heatmap, Zeitreihen, beide Gewichtungen, CSV/XLSX | Umgeschlüsselte Sicht, PDF-Bericht | Verschachtelte Gleichgewichtung |
| Datenschutz | Offenlegungsdienst, Algorithmus A/B, globale Register, Regel H (nach Freigabe E-19), einheitlicher Status, Journal + Sperrmodus (E-27), Eingangspuffer (E-26), Simulator inkl. CP-SAT und Enumeration, Invariantenjob | Datenschutz-Cockpit | ggf. DP für publizierte Kennzahlen |
| Massnahmen | je OE, Status, Sicht nach oben, **Mitarbeitenden-Freigabe** (E-10) | Erinnerungen | – |
| Betrieb | Docker Compose lokal, Jenkinsfile als Code, Backup/Restore inkl. Register-Rehydrierung | Produktive Zielumgebung (E-23), Registry (E-24), Helm | Hochverfügbarkeit, Mandanten-RLS |
| Sprachen | DE (Struktur für FR/IT/EN) | FR, IT, EN | – |

## Bewusst ausgeschlossen

- Freitextantworten (E-02), demografische Merkmale (E-03), Speicherung individueller Antwortbögen (E-01; zur Ausnahme siehe E-26)
- Rankings, personenbezogene Kennzahlen (MA-05)
- Ergebnisse, Rücklauf und Schwellenindikatoren während der Laufzeit (DS-08, E-09)
- Proprietäre Cloud-Dienste (ARC-06), Lizenzierung des Quellcodes vor Klärung der Rechte (E-25, O-07)

## Inkremente

Siehe [Dokument 17](17_Inkrementplanung.md).
