# 10 – Abgrenzung MVP und Ausbaustufen

## Leitgedanke

Das MVP dient der **initialen Nutzung durch eine fachliche Führungsperson mit mehreren Teams**,
ist aber im Daten-, Berechtigungs- und Offenlegungsmodell bereits **vollständig organisationsfähig**.
Später kommen Bedienkomfort, Integrationen und Mandantenverwaltung hinzu – nicht neue Grundmodelle.
Alles, was die Anonymität betrifft, ist bereits im MVP vollständig (kein «Datenschutz kommt später»).

## Übersicht

| Thema | MVP (Stufe 1) | Stufe 2 «Organisation» | Stufe 3 «Übernahme/Skalierung» |
|---|---|---|---|
| Struktur | Beliebig tiefe Hierarchie, Versionierung, Verschieben, Archivieren, Schnappschuss | Lineage-Assistent für Reorganisationen, CSV-Import der Struktur | Mehrere parallele Hierarchien (E-04), Sync aus HR-System (nur Struktur) |
| IAM | OIDC mit mitgeliefertem Keycloak, Rollen/Scopes/Vererbung, SoD-1…3, Audit-Kette | Vier-Augen (SoD-4), IdP-Gruppen→Rollen | Anbindung zentraler IdP (z. B. eIAM), Mandantenverwaltung |
| Fragebogen | Kern + Zusatz (OE, Team), Versionen, Unveränderlichkeit, Herkunftsmerkmal | Vergleichbarkeitserklärung (E-11), Fragenbibliothek | Fragenkatalog-Austausch zwischen Mandanten |
| Kampagnen | Kampagne mit Geltungsbereich, Berichtsperiode, Schnappschuss, Tokens (PDF/CSV), Transparenzseite | Zusammengelegte Befragungseinheiten im Assistenten, Erinnerungen, Serienmail-Versand | Planung wiederkehrender Kampagnen |
| Auswertung | Team, Hierarchie-Aggregat, Heatmap, Zeitreihe (strukturtreu), beide Gewichtungen, CSV/XLSX-Export | Freie Auswertungsgruppen (Antrag/Genehmigung), umgeschlüsselte Sicht, PDF-Bericht | Verschachtelte Gleichgewichtung (E-13), Berichtsvorlagen |
| Datenschutz | Offenlegungsdienst, Algorithmus A und B, globales Register, Z-1…Z-10, Angreifer-Simulator, Invariantenjob | Datenschutz-Cockpit | Externes Review umgesetzt; ggf. DP für publizierte Kennzahlen |
| Massnahmen | Erfassen je OE, Status, Sicht nach oben | Team-Link für Mitarbeitende (E-10), Erinnerungen | – |
| Betrieb | Docker-Compose, PostgreSQL, Jenkins-Pipeline, Backup/Restore-Skripte, Betriebshandbuch | Kubernetes/Helm-Variante, Monitoring-Dashboards | Mandanten-RLS, Hochverfügbarkeit |
| Sprachen | DE (+ Struktur für FR/IT/EN) | FR, IT, EN vollständig | – |

## Bewusst ausgeschlossen (alle Stufen, solange nicht neu entschieden)

- Freitextantworten (E-02), demografische Merkmale (E-03), Einzelantwort-Speicherung (E-01)
- Rankings von Teams/Führungspersonen, personenbezogene Kennzahlen (MA-05)
- Anzeige von Zwischenergebnissen während der Laufzeit (DS-08)
- Proprietäre Cloud-Dienste (ARC-06)

## Grobschätzung (Annahme A-07, zu validieren)

| Stufe | Umfang | Grobaufwand |
|---|---|---|
| MVP | Muss-Stories der Epics EP-01–EP-12 | ca. 8–10 Sprints à 2 Wochen mit 2–3 Entwickelnden |
| Stufe 2 | Soll-Stories | ca. 5–6 Sprints |
| Stufe 3 | Kann-Stories | nach Bedarf |
