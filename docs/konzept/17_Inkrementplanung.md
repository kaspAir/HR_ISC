# 17 – Inkrementplanung

Jedes Inkrement endet mit Review und Freigabe durch den PO. Das nächste beginnt nicht selbstständig.

| Inkrement | Inhalt | Wichtigste Stories | Status |
|---|---|---|---|
| **1 – Technische Basis und Organisationsmanagement** | Repository, Backend, Frontend, PostgreSQL/Flyway, Keycloak/OIDC, Docker Compose, Organisationsmodell, Rollen/Scopes/Vererbung, serverseitige Prüfung, SoD, Audit-Kette, Admin-UI, synthetische Daten, Tests, Jenkinsfile; Nachbesserungen B-001…B-003, N-1…N-7 | US-101…109, US-201…206, US-209 (Modell), US-301…306, US-309, US-312, US-314…317, US-1201 | **abgenommen** (Tag `v0.1.0`, Code-Stand `896263c`) |
| **2.1 – Fragebogenmanagement** | Kategorien, Kern- und Zusatzfragen, stabile IDs, Versionen (Entwurf/veröffentlicht, unveränderlich), Kern- und Zusatzfragebogen, Vererbung entlang der Hierarchie, Vergleichbarkeitserklärung mit Vier-Augen-Prinzip (E-11), Vorschau des effektiven Fragebogens, Reihenfolge, Archivierung, Admin-UI | EP-04 (US-401…407), US-408…412 | **umgesetzt, Review PO ausstehend** ([Bericht](../Inkrement-2.1-Bericht.md)) |
| 2.2 – Umfragekampagnen | Berichtsperioden, Kampagnen mit Geltungsbereich, Struktur-Schnappschuss, Einfrieren von Fragebogen und Parametern, Datenschutz-Vorprüfung | US-501…504, US-510 | geplant |
| 2.3 – Anonyme Teilnahme | Token-Erzeugung (SoD-5), Teilnahmeseite mit Transparenz, Abgabe gemäss E-26 (Eingangspuffer), keine Live-Anzeigen | US-505…509, US-611 | geplant; **E-26 vorher entscheiden** |
| 2.4 – Prototyp statistischer Datenschutz | Prototyp Offenlegungsdienst (Algorithmus A/B, Regel H) und Angreifer-Simulator (Zeilenraum, CP-SAT, Enumeration), Simulation der Sperrraten mit Teams 3–20 | SP-1, US-606, US-612 (Prototyp) | geplant; Grundlage für E-19 |
| 3 – Offenlegungsdienst und Auswertung | produktiver Offenlegungsdienst, Register, Regel H, Auswertungen, Zeitreihen, Exporte, historische Zuweisungen; **vorher US-318, US-319** | EP-06, US-701…706, US-712, US-713, US-311, US-318, US-319 | geplant |
| 4 – Freie und gespeicherte Gruppen, Mitarbeitenden-Freigabe, Massnahmen | Gruppenantrag/-genehmigung, gespeicherte Gruppen, Mitarbeitenden-Ansicht, Massnahmen, SoD-5-Ausnahmeverfahren | US-707, US-711, US-804, EP-08, US-310 | geplant |
| 5 – Betriebsreife | Freigabe-Journal und Sperrmodus (E-27), Backup/Restore-Tests, Invariantenjob, Sicherheits- und Barrierefreiheitsprüfungen, FR/IT/EN, **US-313** | US-610, US-607, US-313, EP-10, EP-11 | geplant |

Die Reihenfolge 3 → 4 ist bewusst gewählt: Freie Gruppen bauen auf dem Offenlegungsdienst auf.
Sie bleiben MVP-Bestandteil (Review v0.1, Ziffer 3).
