# 17 – Inkrementplanung

Jedes Inkrement endet mit Review und Freigabe durch den PO. Das nächste beginnt nicht selbstständig.

| Inkrement | Inhalt | Wichtigste Stories | Status |
|---|---|---|---|
| **1 – Technische Basis und Organisationsmanagement** | Repository, Backend, Frontend, PostgreSQL/Flyway, Keycloak/OIDC, Docker Compose, generisches Organisationsmodell, Rollen/Scopes/Vererbung, serverseitige Prüfung, SoD inkl. SoD-5, Audit-Kette, Admin-UI, synthetische Daten, Tests, Jenkinsfile, Anleitungen | US-101…106, US-108, US-109, US-201…206, US-209 (Modell), US-301…306, US-309, US-312, US-1201 | umgesetzt, Review PO ausstehend ([Bericht](../Inkrement-1-Bericht.md)) |
| 2 – Fragebogen, Kampagnen, Teilnahme | Kern- und Zusatzfragebogen, Versionen, Vergleichbarkeit (Vier-Augen), Kampagnen, Schnappschuss, Tokens, Teilnahmeseite, Eingangspuffer (E-26) | EP-04, EP-05, US-611 | geplant |
| 3 – Offenlegungsdienst und Auswertung | Algorithmus A/B, Register F_M/F_V, Regel H (E-19), Simulator (linear, CP-SAT, Enumeration), Team-/OE-/Value-Stream-Auswertung, Zeitreihen, Exporte, historische Zuweisungen | EP-06, US-701…706, US-712, US-713, US-311 | geplant |
| 4 – Freie und gespeicherte Gruppen, Mitarbeitenden-Freigabe, Massnahmen | Gruppenantrag/-genehmigung, gespeicherte Gruppen, Mitarbeitenden-Ansicht, Massnahmen, SoD-5-Ausnahmeverfahren | US-707, US-711, US-804, EP-08, US-310 | geplant |
| 5 – Betriebsreife | Freigabe-Journal und Sperrmodus (E-27), Backup/Restore-Tests, Invariantenjob, Sicherheits- und Barrierefreiheitsprüfungen, FR/IT/EN | US-610, US-607, EP-10, EP-11 | geplant |

Die Reihenfolge 3 → 4 ist bewusst gewählt: Freie Gruppen bauen auf dem Offenlegungsdienst auf.
Sie bleiben MVP-Bestandteil (Review v0.1, Ziffer 3).
