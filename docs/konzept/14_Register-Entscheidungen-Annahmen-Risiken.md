# 14 – Register: Entscheidungen, Annahmen, Restrisiken (v0.2)

Status: **entschieden** = PO-Entscheid gemäss Review v0.1; **vorgeschlagen** = Vorschlag liegt vor,
PO-Entscheid ausstehend; **offen** = noch zu klären.

## 1. Entscheidungen

| ID | Thema | Entscheid / Vorschlag | Status | Dok. |
|---|---|---|---|---|
| E-01 | Keine individuellen Antwortbögen, nur Zähler | genehmigt (siehe E-26) | entschieden | 01 |
| E-02 | Keine Freitextantworten im MVP | genehmigt | entschieden | 01 |
| E-03 | Keine demografischen Merkmale | genehmigt | entschieden | 01 |
| E-04 | Parallele Hierarchien | architektonisch vorbereitet (`hierarchy_id`), funktional später | entschieden | 01 |
| E-05 | Trennung Token-Ausgabe / Ergebniszugriff (SoD-5) | im MVP unterstützt, im Produktivbetrieb aktiv; Abweichung nur mit organisatorischer Freigabe | entschieden | 02 |
| E-06 | Historische Zugriffsrechte | nach aktueller Verantwortung; abweichende Rechte ausdrücklich vergebbar; Berechnungen strukturtreu | entschieden | 02 |
| E-07 | OIDC mit Keycloak | genehmigt | entschieden | 02 |
| E-08 | Externe Audit-Verankerung | vorbereiten (Kettenkopf exportierbar); Ablage offen | entschieden / Ablage offen | 02 |
| E-09 | Laufende Umfragen | keine Ergebnisse, Rücklaufquoten oder Schwellenindikatoren | entschieden | 03 |
| E-10 | Mitarbeitenden-Freigabe | im MVP, gleiche Datenschutzregeln | entschieden | 03 |
| E-11 | Vergleichbarkeitserklärung | nur ausdrücklicher fachlicher Entscheid mit Vier-Augen | entschieden | 04 |
| E-12 | Skala | 1–5 + «Nicht beurteilbar», Fragen auslassbar | entschieden | 04 |
| E-13 | Gleichgewichtung | flach | entschieden | 05 |
| E-14 | Exporte | keine Rohdaten, keine statistischen Summen | entschieden | 05 |
| E-15 | Konfidenzintervalle | nicht im MVP | entschieden | 05 |
| E-16 | Vorrangregel | Aggregat-Vorrang Standard, konfigurierbar, je Kampagne eingefroren | entschieden | 07 |
| E-17 | Sperrmuster | je Frage; unvollständige Kategorien und eingeschränkte Vergleichbarkeit kennzeichnen | entschieden | 07 |
| E-18 | k | harte Untergrenze 5, höher konfigurierbar, je Kampagne eingefroren | entschieden | 07 |
| E-19 | Einstimmigkeitsschutz | **Regel H1–H6** | vorgeschlagen | 16 §3 |
| E-20 | Differential Privacy | nicht im MVP | entschieden | 07 |
| E-21 | Freie Auswertungsgruppen | im MVP, zentrale Prüfung + Datenschutzgenehmigung | entschieden | 07 |
| E-22 | Stack | Java 21, Spring Boot, PostgreSQL, React, TypeScript – gepflegte Versionen | entschieden | 13, ADR-0002 |
| E-23 | Zielumgebung | lokal Docker Compose; produktiv offen | entschieden / produktiv offen | 13 |
| E-24 | Registry | nicht festgelegt, konfigurierbar | entschieden / offen | 13 |
| E-25 | Repository | ursprünglich privat; **geändert 2026-12-11 durch PO:** Repository öffentlich auf GitHub. Keine Lizenz vergeben – Nutzungsrechte bis zur Klärung (O-07) vorbehalten | entschieden (geändert) | 13 |
| E-26 | Schutz gegen DB-/WAL-/Backup-Zugriff | **Variante B** verschlüsselter Eingangspuffer, Verbuchung nach Abschluss (berührt E-01 formal) | vorgeschlagen | 16 §2.7 |
| E-27 | Register nach Restore | externes Freigabe-Journal, Sperrmodus, Rehydrierung | vorgeschlagen | 16 §4 |
| E-28 | Benutzerverknüpfung | Vorab-Erfassung über Benutzername; Erstbindung an (`issuer`, `sub`) nur für aktive Konten innerhalb der Bindungsfrist (Standard 14 Tage), bei erfasster E-Mail nur mit verifizierter, gleicher Adresse; atomar; danach unveränderlich | **entschieden mit Bedingungen (Zwischenreview):** Benutzername nur in Entwicklung; produktiv `issuer`/`sub` (bevorzugt) oder verifizierte E-Mail eines vertrauenswürdigen IdP; Wiederherstellungsverfahren im Backlog; **Modi SUBJECT (Standard), VERIFIED_EMAIL, USERNAME_DEV (nur development), Startverweigerung – umgesetzt (N-5)** | ADR-0004, ADR-0008 §2a |
| E-30 | Sichtbarkeit globaler Konten | Sichtbarkeitsmodell akzeptiert; **abweichend:** Deaktivierung (und bindungsrelevante Felder) nur mandantenweit; exakte Suche ohne Wildcards, minimale Angaben, protokolliert, Rate-Limit vor Produktion | entschieden – umgesetzt (N-6, N-7) | ADR-0008 §1 |
| E-30a | Eigenes Recht `IAM_USER_ADMIN` für Kontoverwaltung | genehmigt; Rollenvorlage `USER_ADMIN` | entschieden – umgesetzt | ADR-0008 |
| E-30b | SoD-Konflikt durch Strukturänderung | ablehnen (409) mit auf den eigenen Bereich beschränkten Angaben; auch für künftige Stichtage | entschieden – umgesetzt | ADR-0009 |
| E-29 | Zeitliche Gültigkeit von Strukturänderungen | Änderungen nur am Ende der Zeitachse (keine rückwirkenden Einfügungen); gleicher Stichtag ersetzt die Version des Tages, Vorher-Zustand im Audit | vorgeschlagen (Inkrement 1 umgesetzt) | ADR-0003 |

## 2. Offene Punkte

| ID | Punkt | Status |
|---|---|---|
| O-01 | Jenkins, Registry, produktive Zielumgebung | später; Pipeline als Code vorbereitet |
| O-02 | Rechtliche, datenschutz-, personalrechtliche und Informationssicherheitsprüfung | vor produktiver Nutzung |
| O-03 | Unabhängiges Review des Offenlegungskonzepts | Voraussetzung für produktive Nutzung |
| O-04 | Teamgrössen | synthetisch 3–20, inkl. < 5 und niedrigem Rücklauf |
| O-05 | Datenschutzrolle | technisch vorgesehen; Besetzung offen |
| O-06 | Kernfragenkatalog | PO liefert; bis dahin synthetische Beispielfragen |
| O-07 | Eigentums- und Nutzungsrechte am Quellcode | vor Weitergabe zu klären |
| O-08 | Ablage externe Verankerung / Freigabe-Journal (E-08, E-27) | offen |
| O-09 | Schlüsselverwahrung für Eingangspuffer (E-26) | offen, Betriebsanforderung |

## 3. Annahmen

| ID | Annahme | Auswirkung bei Abweichung |
|---|---|---|
| A-01 | ~~Keine frühere Konzeption~~ – durch Review v0.1 bestätigt | – |
| A-02 | MVP mit einem Mandanten | gering |
| A-03 | Teams 3–20 Personen (O-04) | Sperrraten |
| A-04 | Endausbau bis ca. 2 000 Befragungseinheiten / 20 000 Teilnehmende je Kampagne | NFR |
| A-05 | Befragung etwa quartalsweise | gering |
| A-06 | Jenkins-Agents mit Docker (später) | Pipeline-Anpassung |
| A-07 | Aufwandsschätzung grob (± 50 %) | Planung |
| A-08 | NFR-Zahlen Vorschläge | Neu festlegen |
| A-09 | Java/Spring bei späterer Übernahme betreibbar | – (E-22 entschieden) |
| A-10 | Browserzugang der Teilnehmenden | Netzwerkzone |
| A-11 | Rechtliche Grundlage vorhanden | O-02 |
| A-12 | Tokenverteilung ausserhalb des Systems; keine Teammitglieder erfasst | – |
| A-13 | Entwicklungsumgebung: nur Docker vorausgesetzt (kein lokales JDK/Node) | ADR-0005 |

## 4. Restrisiken (DS-10)

| ID | Restrisiko | Eintritt | Schaden | Massnahmen | Änderung v0.2 |
|---|---|---|---|---|---|
| R-01 | Scheinteilnehmende (Sybil) | gering | hoch | SoD-5 aktiv, Token-Obergrenze, Transparenz, Protokoll | Eintritt gesenkt |
| R-02 | Insiderwissen (eigene/fremde Antworten) | mittel | mittel | höheres k für sensible Fragen | – |
| R-03 | Einstimmigkeit: in Gruppen ≥ k_dist sichtbar; probabilistische Schlüsse («fast alle») bleiben | gering–mittel | mittel | Regel H | präzisiert |
| R-04 | Inferenz über Befragungswellen (Panel) | mittel | gering–mittel | Hinweis, Mindestdifferenz | – |
| R-05 | Parallele Kampagnen | gering | mittel | Planungswarnung | – |
| R-06 | Privilegierter technischer Zugriff | gering | hoch | E-26 Variante B, Schlüsseltrennung; Rest: Teilnahmezeitpunkte, Vollzugriff DB+Schlüssel | reduziert (nach E-26) |
| R-07 | Zweckentfremdung als Leistungscontrolling | mittel | hoch | keine Rankings, Nutzungsbedingungen | – |
| R-08 | Teilnahmezahlen per Differenz | gering | gering | H6: nur für freigegebene Gruppen | weitgehend behoben |
| R-09 | Implementierungsfehler | gering | hoch | Simulator (linear, CP-SAT, Enumeration), Invariantenjob, Review | – |
| R-10 | Sozialer Druck | mittel | mittel | Kommunikation | – |
| R-11 | Nutzwert (viele Sperrungen) | mittel–hoch | mittel | Zusammenlegung, TS-DS-6; Regel H und freie Gruppen erhöhen Sperrraten | erhöht |
| R-12 | Rechtliches Risiko | unbekannt | hoch | O-02 | – |
| R-13 | Restinformation durch ergebnisabhängige Verweigerung (H4) | gering | gering | einheitlicher Status, Seltenheit | neu |
| R-14 | Verlust von DB **und** Freigabe-Journal | sehr gering | hoch | getrennte Ablage; Notfall: Sperrung | neu |
| R-16 | Einschalten einer strengeren SoD-Einstellung bei bestehenden Konflikten wird nicht verhindert (Bericht weist sie aus) | gering | mittel | Einstellungen nur per SQL durch Betrieb; Trigger serialisiert; Bericht. **PO: vor Freigabe des Ergebniszugriffs (Inkrement 3) zu behandeln – US-319 (fail closed)**; Verschärfungen bestehender Konflikte: US-318 | offen bis Inkrement 3 |
| R-17 | Abfragebegrenzung der Suche nur je Instanz (In-Memory) | gering | gering | vor horizontaler Skalierung gemeinsamen Zähler einführen | **akzeptiert (PO) als Einschränkung für Mehr-Instanz-Betrieb** |
| R-15 | Inkrement 1: MFA im Entwicklungs-Realm nicht erzwungen | – (nur Entwicklung) | – | Produktiv-Realm erzwingt MFA (vor produktiver Nutzung umzusetzen) | neu |
