# 14 – Register: Offene Entscheidungen, Annahmen, Restrisiken

Status: **offen** = PO-Entscheid nötig; **empfohlen** = Vorschlag liegt vor, gilt mit Freigabe des Konzepts als angenommen, sofern der PO nicht widerspricht.

## 1. Entscheidungen

| ID | Thema | Empfehlung | Status | Dok. |
|---|---|---|---|---|
| E-01 | Keine Einzelantworten, nur Zähler (keine Kreuzauswertungen) | so umsetzen | empfohlen | 01 |
| E-02 | Keine Freitextantworten im MVP | so umsetzen | empfohlen | 01 |
| E-03 | Keine demografischen Merkmale | so umsetzen | empfohlen | 01 |
| E-04 | Parallele Hierarchien | Modell vorbereiten, Funktion Stufe 3 | **offen** | 01 |
| E-05 | Trennung Token-Ausgabe / Ergebniszugriff je Team | konfigurierbar, im MVP aus | **offen** | 02 |
| E-06 | Historische Ergebnisse: Berechtigung nach heutiger und/oder damaliger Struktur | Vereinigung beider | **offen** | 02 |
| E-07 | Nur OIDC, Keycloak im MVP | so umsetzen | empfohlen | 02 |
| E-08 | Externe Verankerung der Audit-Kette | täglicher Hash in separater Ablage | **offen** (Ablage?) | 02 |
| E-09 | Keine Live-Teilnehmerzahl, nur Schwellenindikator | so umsetzen | empfohlen | 03 |
| E-10 | Massnahmen-Link für Mitarbeitende | Stufe 2 | **offen** | 03 |
| E-11 | Vergleichbarkeitserklärung für Frageversionen | zulassen, nur Kern, Vier-Augen | **offen** | 04 |
| E-12 | Standardskala | 1–5 + «kann ich nicht beurteilen» | **offen** | 04 |
| E-13 | Gleichgewichtung flach oder verschachtelt | flach im MVP | empfohlen | 05 |
| E-14 | Exporte ohne Summen | so umsetzen | empfohlen | 05 |
| E-15 | Konfidenzintervalle | nein im MVP | empfohlen | 05 |
| E-16 | Vorrangregel sekundäre Sperrung | Aggregat-Vorrang (kleinste Untergruppe sperren) | **offen** | 07 |
| E-17 | Sperrmuster je Frage oder einheitlich | einheitlich für Kern, je Frage für Zusatz | **offen** | 07 |
| E-18 | Untergrenze für k | hart 5, nur Erhöhung | **offen** | 07 |
| E-19 | Einstimmigkeitsschutz | nicht im MVP, Restrisiko R-03 | **offen** | 07 |
| E-20 | Differential Privacy | nicht im MVP | empfohlen | 07 |
| E-21 | Freie Gruppen nur mit Genehmigung Datenschutz | so umsetzen | **offen** | 07 |
| E-22 | Technologiestack | Java 21/Spring Boot/PostgreSQL/React | **offen** | 13 |
| E-23 | Zielumgebung (VM + Compose vs. Kubernetes) | VM + Compose im MVP | **offen** | 13 |
| E-24 | Container-Registry | selbst gehostet (Harbor/Nexus) | **offen** | 13 |
| E-25 | Lizenz und Sichtbarkeit des Repositorys | Lizenz vor Codebeginn; privat bis Klärung | **offen** | 13 |

## 2. Offene Punkte (Klärung ausserhalb der Entwicklung)

| ID | Punkt | Verantwortlich (Vorschlag) |
|---|---|---|
| O-01 | Jenkins, Registry, Zielumgebungen, Netzwerkzone, Domain/TLS | PO + Betrieb |
| O-02 | Rechtliche Würdigung (Datenschutzgesetz, Personalrecht, Informationssicherheit/Schutzbedarfsanalyse, Mitwirkung Personalvertretung) | PO + Datenschutzberatung/Rechtsdienst |
| O-03 | Externes Review des Offenlegungskonzepts (Dok. 07) | PO |
| O-04 | Reale Verteilung der Teamgrössen für die Simulation TS-DS-6 | PO |
| O-05 | Benennung Datenschutzverantwortung (Rolle für Gruppen-Genehmigung) | PO |
| O-06 | Kernfragen-Katalog (Inhalte) – fachlich, nicht Teil dieses Konzepts | PO / HR-Fachstelle |

## 3. Annahmen

| ID | Annahme | Auswirkung bei Abweichung |
|---|---|---|
| A-01 | Es existiert keine frühere Konzeption im Projekt; dieses Konzept ersetzt sie vollständig. | Abgleich nötig |
| A-02 | MVP mit einem Mandanten. | gering (Modell vorbereitet) |
| A-03 | Teams haben typischerweise 5–15 Personen. | Unterdrückungsrate steigt bei kleineren Teams stark |
| A-04 | Endausbau bis ca. 2 000 Befragungseinheiten / 20 000 Teilnehmende je Kampagne. | NFR-Anpassung |
| A-05 | Befragungsfrequenz etwa quartalsweise. | gering |
| A-06 | Jenkins mit Docker-fähigen Agents ist verfügbar. | Pipeline-Anpassung |
| A-07 | Aufwandsschätzung Dok. 10 ist grob (± 50 %). | Planung |
| A-08 | NFR-Zahlen in Dok. 11 sind Vorschläge. | Neu festlegen |
| A-09 | Java/Spring-Ökosystem ist bei einer späteren Übernahme (z. B. ISC-EJPD) betreibbar. | Stackwechsel vor Codebeginn |
| A-10 | Teilnehmende haben Browserzugang (Desktop oder Mobilgerät), ggf. auch ausserhalb des Firmennetzes. | Erreichbarkeit/Netzwerkzone |
| A-11 | Für die Durchführung besteht eine ausreichende rechtliche und personalrechtliche Grundlage (zu bestätigen, O-02). | Projektstopp möglich |
| A-12 | Teammitglieder werden nicht im System erfasst; die Tokenverteilung erfolgt ausserhalb. | – |

## 4. Restrisiken (DS-10: technisch nicht ausschliessbar)

| ID | Restrisiko | Eintritt | Schaden | Verbleibende Massnahmen |
|---|---|---|---|---|
| R-01 | **Scheinteilnehmende (Sybil):** Wer Tokens verteilt, kann selbst k−1 Tokens verwenden und so die Antwort der einzigen echten Person isolieren. | gering–mittel | hoch | Tokenzahl für Teilnehmende sichtbar, Warnungen, Audit der Tokenerzeugung, Verteilung durch Dritte, optional SoD (E-05), Nutzungsbedingungen |
| R-02 | **Insiderwissen:** Teilnehmende kennen ihre eigene Antwort (und evtl. die anderer) und können bei kleinen n Rückschlüsse auf die übrigen ziehen. | mittel | mittel | Höheres k für sensible Fragen; Kommunikation |
| R-03 | **Einstimmigkeit:** Antworten alle ≥ k Personen eines Atoms gleich, ist jede Einzelantwort bekannt (z. B. Mittel 1.0). | gering–mittel | mittel | Verteilung erst ab n ≥ 10; Transparenz; E-19 |
| R-04 | **Inferenz über Befragungswellen:** Bei kleinen Zusammensetzungsänderungen kann eine Veränderung plausibel einer Person zugeschrieben werden (statistisch, nicht exakt). | mittel | gering–mittel | Hinweis «Zusammensetzung geändert», Mindestdifferenz |
| R-05 | **Parallele Kampagnen** mit gleicher Frage und überlappenden Teilnehmenden. | gering | mittel | Planungswarnung |
| R-06 | **Privilegierter technischer Zugriff:** Wer während der Laufzeit DB oder Backups wiederholt liest, kann die Zähleränderung einer einzelnen Abgabe beobachten und mit Wissen über den Abgabezeitpunkt verknüpfen. | gering | hoch | SoD, getrennte DB-Rollen, Zugriffsprotokoll, Vier-Augen für DB-Zugriff, verschlüsselte Backups; Ausbaustufe: verzögerte gebündelte Verbuchung |
| R-07 | **Zweckentfremdung** als Leistungs-/Disziplinarcontrolling (z. B. Druck auf schlecht bewertete Teamleitungen). | mittel | hoch | Keine Rankings, Nutzungsbedingungen, Revision; primär organisatorisch |
| R-08 | **Teilnahmezahlen** kleiner Teams sind per Differenz ermittelbar (z. B. «nur 2 haben teilgenommen»). | mittel | gering | Bewusst akzeptiert; keine Antwortinformation |
| R-09 | **Implementierungsfehler** im Offenlegungs- oder Berechtigungscode. | gering | hoch | Angreifer-Simulator, Invariantenjob, Mutationstests, Pen-Test, externes Review |
| R-10 | **Sozialer Druck** zur Teilnahme oder zum Vorzeigen der Antworten. | mittel | mittel | Kommunikation, Freiwilligkeit; nicht technisch lösbar |
| R-11 | **Nutzwertrisiko:** In Organisationen mit vielen Kleinstteams führt der Schutz zu vielen gesperrten Ergebnissen. | mittel | mittel (fachlich) | Zusammengelegte Befragungseinheiten, Simulation TS-DS-6 vor Rollout |
| R-12 | **Rechtliches Risiko:** Ob die Aggregate rechtlich als anonym gelten, ist durch die zuständigen Stellen zu bestätigen. | unbekannt | hoch | O-02 vor Produktivbetrieb |
