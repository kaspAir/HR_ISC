# 11 – Überprüfbare Akzeptanzkriterien

Form: *Gegeben / Wenn / Dann*. Jedes Kriterium ist automatisiert (A) oder manuell/Review (R) prüfbar.
Zahlenwerte in NFR sind **Annahmen (A-08)** und vom PO zu bestätigen.
**v0.2:** Ergänzungen gemäss Review PO; Kriterien, die in Inkrement 1 geprüft werden, sind in [Dokument 17](17_Inkrementplanung.md) aufgeführt.

## 1. Funktionale Kriterien

### Organisation (ORG)

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-ORG-1 | Gegeben ein neuer OE-Typ «Tribe» mit Bezeichnungen DE/FR, wenn eine OE dieses Typs angelegt wird, dann erscheint überall die konfigurierte Bezeichnung; der Quellcode enthält keine organisationsspezifischen Typnamen (statische Suche nach Liste verbotener Begriffe). | A |
| AK-ORG-2 | Eine Struktur mit 12 Ebenen kann angelegt und ausgewertet werden; ein Zyklus (OE unter eigenen Nachfahren) wird mit Fehler 409 abgelehnt. | A |
| AK-ORG-3 | Wenn Team X am 1.3. von A nach B verschoben wird, dann liefert die Stichtagsstruktur 28.2. X unter A und 1.3. X unter B; Ergebnisse einer im Januar veröffentlichten Kampagne zeigen X weiterhin unter A (Kennzeichnung «Stand Kampagne»). | A |
| AK-ORG-4 | Eine archivierte OE kann nicht in den Geltungsbereich einer neuen Kampagne aufgenommen werden; ihre historischen Ergebnisse bleiben für Berechtigte abrufbar. | A |
| AK-ORG-5 | Strukturabfrage zu beliebigem Stichtag liefert exakt die damals gültigen Versionen (Property-Test gegen Referenzimplementierung). | A |
| AK-ORG-6 | Das Datenmodell enthält keine Tabelle/Spalte mit Namen, E-Mail oder Personalnummer von Teilnehmenden (Schema-Review + automatischer Schema-Check). | A+R |
| AK-ORG-8 | Jede OE-Version trägt eine `hierarchy_id` (Standard-Hierarchie); Strukturabfragen und Zyklusprüfung arbeiten je Hierarchie (Vorbereitung E-04). | A |
| AK-ORG-7 | Bei Merge von Team A und B zu C zeigt die Zeitreihe von C vor dem Merge keine Werte, aber den Hinweis «hervorgegangen aus A, B». | A |

### Berechtigungen (IAM)

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-IAM-1 | Anmeldung erfolgt nur über OIDC; Wechsel des Issuers per Konfiguration ohne Neubuild funktioniert (Test mit zweitem Keycloak-Realm). Benutzer mit `RESULT_READ` ohne MFA werden abgewiesen. | A |
| AK-IAM-2 | Eine neu konfigurierte Rolle aus Katalogrechten wirkt ohne Neustart. | A |
| AK-IAM-3 | Benutzer mit `RESULT_READ` auf Bereich B (vererbt) sieht alle Teams unter B, keine ausserhalb; mit zweiter Zuweisung auf Team Z zusätzlich Z. | A |
| AK-IAM-4 | Für **jeden** Endpunkt der API existiert ein Test «unberechtigt → 403/404»; ein Endpunkt ohne Prüfannotation lässt den Build scheitern. | A |
| AK-IAM-5 | Zuweisung von `RESULT_READ` an einen Benutzer mit `SYS_OPERATE` wird abgelehnt; Selbstzuweisung wird abgelehnt. | A |
| AK-IAM-7 | Mit aktiver Mandanteinstellung wird die Zuweisung einer Rolle mit `TOKEN_ISSUE` abgelehnt, wenn derselbe Benutzer `RESULT_READ`/`RESULT_EXPORT` in einem überschneidenden Geltungsbereich hat – und umgekehrt. Nicht überschneidende Bereiche sind zulässig. | A |
| AK-IAM-8 | Eine SoD-5-Ausnahme ist nur mit Begründung und Freigabe durch eine zweite berechtigte Person möglich und wird protokolliert. | A |
| AK-IAM-9 | Ohne historische Zuweisung sieht eine Führungsperson Kampagnen nur für OE, für die sie heute verantwortlich ist; mit ausdrücklicher historischer Zuweisung zusätzlich die zugewiesenen Schnappschuss-Einheiten. | A |
| AK-IAM-10 | Ohne Konfiguration gilt Bindungsmodus SUBJECT; `USERNAME_DEV` ausserhalb `development` verhindert den Start; im Modus SUBJECT melden sich nur vorab zugeordnete Identitäten an; im Modus VERIFIED_EMAIL nur mit erfasster, verifizierter, gleicher E-Mail eines vertrauenswürdigen Ausstellers; bestehende Bindungen sind unveränderlich. | A |
| AK-IAM-11 | Deaktivierung, Reaktivierung, E-Mail- und Identitätsänderung nur mit mandantenweitem `IAM_USER_ADMIN`; `IAM_USER_ADMIN` allein erlaubt keine Rollenvergabe. | A |
| AK-IAM-12 | Zwei gleichzeitige Änderungen (Zuweisungen, Rollendefinition, Struktur), die zusammen eine SoD-Regel verletzen würden, sind nie beide erfolgreich; Änderungen an Mandanteneinstellungen warten auf die Invarianten-Sperre. | A |
| AK-IAM-13 | Eine Zuweisung kann die eigene Berechtigung (Recht, Bereich, Zeitraum inkl. geplanter Strukturänderungen) an keinem Tag überschreiten; Lücken werden nicht überbrückt. | A |
| AK-IAM-14 | Rollen-, Struktur- und Zuweisungsänderungen, die heute oder an einem geplanten künftigen Stichtag eine SoD-Verletzung erzeugen, werden abgelehnt; die Ablehnung nennt nur Konten und Zuweisungen im eigenen Bereich. | A |
| AK-IAM-15 | Benutzersuche nur exakt (Wildcards/Teilsuche → 400 bzw. 404), Antwort nur id/username/displayName, jede Suche protokolliert ohne Suchbegriff, ab 31 Suchen je Stunde 429. | A |
| AK-IAM-16 | Eine Rollen- oder Strukturänderung, die einen bestehenden SoD-Konflikt zeitlich vorverlagert oder um weitere Zeiträume/Zuweisungen erweitert, wird abgelehnt (US-318). | A |
| AK-IAM-17 | Ein Konto mit aktuellem SoD-Konflikt erhält auf keinem Kanal Ergebniszugriff (US-319). | A |
| AK-IAM-6 | Jede Rollenänderung erzeugt genau einen Audit-Eintrag mit Vorher/Nachher; Manipulation eines Eintrags in der DB wird von der Kettenprüfung erkannt; das Protokoll enthält keine Einträge zu Token-Prüfungen oder Abgaben. | A |

### Fragebogen (FB)

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-FB-1 | Eine Textänderung an einer Frage erzeugt Version n+1 mit gleicher Frage-ID; Version n bleibt unverändert abrufbar. | A |
| AK-FB-2 | UPDATE auf eine veröffentlichte Frage-/Fragebogenversion scheitert auf DB-Ebene (Trigger), auch bei direktem SQL. | A |
| AK-FB-3 | Eine untergeordnete OE kann Kernfragen weder entfernen noch ändern (kein API-Pfad; Versuch über generische Endpunkte → 403). Verbindliche Zusatzfragen der Abteilung erscheinen bei allen Teams darunter. | A |
| AK-FB-4 | Der effektive Fragebogen entspricht der Formel in Dok. 04 §2 (Golden-Tests mit 3-Ebenen-Struktur). | A |
| AK-FB-6 | Kategorien (Kern und je OE) mit mehrsprachigen Bezeichnungen und Reihenfolge; der effektive Fragebogen ist nach Kategorie-Reihenfolge und Position geordnet. | A |
| AK-FB-7 | Je Frage höchstens ein Entwurf; nur Entwürfe sind bearbeitbar; eine neue Version entsteht aus der zuletzt veröffentlichten; Fragebogen lassen sich nur mit veröffentlichten Fragen veröffentlichen. | A |
| AK-FB-8 | Archivierte Fragen/Kategorien sind für neue Entwürfe gesperrt; ihre Historie bleibt lesbar. | A |
| AK-FB-9 | Kern nur mit mandantenweitem QNR_EDIT_CORE; Zusatz der OE X nur mit QNR_EDIT_SUPPLEMENT auf X; Lesen/Vorschau nur im eigenen Bereich; unbekannte Objekte ohne Existenzauskunft. | A |
| AK-FB-10 | Vergleichbarkeitserklärung: beantragende Person kann nicht selbst entscheiden (Dienst und DB); entschiedene Erklärungen unveränderlich; Skalen-/Polaritätswechsel nicht erklärbar. | A |
| AK-FB-5 | Zeitreihen verbinden nur Werte gleicher Frageversion oder erklärter Vergleichbarkeitsfamilie; bei Skalenänderung ist eine Erklärung nicht möglich. | A |

### Umfragen (UM)

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-UM-1 | Jede Kampagne referenziert genau eine Berichtsperiode. | A |
| AK-UM-2 | Eine Kampagne über eine OE mit Nachkommen erzeugt je Befragungseinheit eine Umfrage mit identischem Kernteil. | A |
| AK-UM-3 | Nach Veröffentlichung verändert eine Strukturänderung den Schnappschuss nicht; `k` der Kampagne bleibt bei Mandantenänderung von k unverändert. | A |
| AK-UM-4 | Eine Kampagne mit einem Team im Grössenband «1–4» erzeugt eine Warnung mit Zusammenlegungsvorschlag; eine Zusatzfrage mit «Geschlecht» blockiert bis zur Freigabe. | A |
| AK-UM-5 | In der DB existiert für Tokens nur ein Hash; Erzeugung zweier Pakete ergibt keine Kollision bei 10⁶ Tokens; Klartext ist nach Download nicht wieder abrufbar. | A |
| AK-UM-6 | Die Teilnahmeseite zeigt vor Start: Anonymitätszusagen, k, ausgegebene Tokenzahl, Sichtbarkeit nach Ebenen, Link auf Regelbeschreibung (Review durch PO/Datenschutz). | R |
| AK-UM-7 | Nach einer Abgabe existiert keine neue Zeile ausser Zählererhöhungen und Token-Statuswechsel (DB-Diff-Test); keine Zeitstempelspalte wurde geschrieben; Webserver-/App-Log enthält weder Token noch Antworten (Log-Scan im Test). Zweite Verwendung desselben Tokens → abgelehnt. | A |

### Datenschutz (DS)

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-DS-1 | Kein Modul ausser `disclosure` greift auf `answer_counter` zu (ArchUnit); die DB-Rolle der Reporting-Komponente hat kein SELECT-Recht darauf ausser über die Disclosure-Rolle. | A |
| AK-DS-2 | k ist je Mandant konfigurierbar (≥ 5, Standard 5) und je Frage erhöhbar. | A |
| AK-DS-3 | Für das Beispiel Dok. 07 §3 (A=8, B=7, C=3) liefert die Standardfreigabe {A, Abteilung} und sperrt B sekundär, C primär. | A |
| AK-DS-4 | Register-Einträge können nicht gelöscht/geändert werden (Trigger); jede angezeigte/exportierte Gruppe hat einen Register-Eintrag. | A |
| AK-DS-5 | Nach Freigabe von A und B wird die freie Gruppe {A, C} (n_C = 3) abgelehnt; Gruppe {A, B, C, D} mit D (n_D = 6) einzeln frei wird ebenfalls abgelehnt ({C} wäre exponiertes Atom). Gruppe {C, E} mit n_E = 4, wobei weder C noch E in einer freigegebenen Gruppe liegen, wird angenommen (Atom {C, E}, n = 7). | A |
| AK-DS-6 | Gleichgewichtung schliesst gesperrte Teams aus und weist «über m von n Teams» aus; mit < 2 freien Teams kein Wert. Kategoriewert nur bei vollständig freigegebenen Fragen. | A |
| AK-DS-7 | Angreifer-Simulator: 10 000 Zufallsszenarien (≤ 12 Blätter, bis 30 Gruppenanfragen, inkl. Gleichgewichtung und Umschlüsselung) ohne einzige Rekonstruktion einer Teilmenge mit 0 < n < k. | A |
| AK-DS-8 | Während der Laufzeit liefert jede Ergebnis-, Rücklauf- und Status-API ausser «läuft»/Tokenzahl die Antwort 409 «Kampagne läuft»; es existiert kein Schwellenindikator (v0.2). | A |
| AK-DS-9 | Ein künstlich injizierter Register-Verstoss wird vom Invariantenjob innerhalb eines Laufs gemeldet. | A |
| AK-DS-11 | Für «gesperrt wegen n < k», «sekundär gesperrt», «H4-verweigert» und «Gruppe abgelehnt» sind HTTP-Status und Antwortkörper byte-identisch (v0.2). | A |
| AK-DS-12 | Verteilung, SD und Top-2 erscheinen nur für Gruppen der Stufe V (Atome ≥ k_dist); Mittelwerte ausserhalb [1.5; 4.5] in Stufe M werden gekappt; Gegenbeispiel Dok. 16 §2.3 wird nicht offengelegt. | A |
| AK-DS-13 | Backup → neue Gruppenfreigabe → Restore: Anwendung startet im Sperrmodus; nach Rehydrierung aus dem Journal enthält das Register die Freigabe; erst dann werden Ergebnisse ausgeliefert. | A |
| AK-DS-14 | Während einer laufenden Kampagne enthält die DB keine unverschlüsselten Antworten und keine Zähleränderungen; nach Abschluss sind Puffer gelöscht und Schlüssel vernichtet (nach Entscheid E-26). | A |
| AK-DS-15 | CP-SAT-Prüfung und Enumerations-Orakel liefern für 10 000 Kleinstszenarien identische Ergebnisse; in keinem freigegebenen Szenario ist für ein Team ein Wert für alle Mitglieder erzwungen. | A |
| AK-DS-10 | UI, CSV, XLSX und API liefern für dieselbe Anfrage identische Werte und Sperrmarkierungen (Paritätstest). | A |

### Reporting (REP)

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-REP-1 | Teamansicht zeigt je Frage Wert, n, Herkunft (Kern/Zusatz/Team), Rücklauf, Methode. | A+R |
| AK-REP-2 | Rechenbeispiel Dok. 05 §4 ergibt exakt 3.8 / 1.1 / 3.7 / 63 %; NA beeinflusst Mittel nicht; kein Code-Pfad aggregiert gerundete Werte (Review + Test mit Werten, bei denen falsche Aggregation abweicht). | A+R |
| AK-REP-3 | Methode ist umschaltbar, Standard ist «gewichtet»; die gewählte Methode ist in Ansicht und Export ausgewiesen. | A |
| AK-REP-4 | Heatmap ordnet nach Struktur, nicht nach Wert; es gibt keine Sortierfunktion nach Ergebniswert. | A+R |
| AK-REP-5 | Zeitreihe über 4 Kampagnen mit Teamzugang zeigt Hinweis «Zusammensetzung geändert» mit Detail. | A |
| AK-REP-6 | Export nur mit `RESULT_EXPORT`; Exportinhalt = Ansicht (AK-DS-10); jeder Export protokolliert. | A |
| AK-REP-7 | Freie Gruppe nur aus Teams im eigenen Scope; ohne Genehmigung keine Ergebnisse. | A |
| AK-REP-9 | Eine gespeicherte Gruppe wird in jeder Kampagne neu geprüft; eine Ablehnung in Kampagne 2 beeinflusst die Freigabe in Kampagne 1 nicht. | A |
| AK-REP-10 | Value-Stream-Auswertungen funktionieren sowohl als Hierarchieebene als auch als gespeicherte Gruppe. | A |
| AK-REP-8 | Umgeschlüsselte Sicht ist sichtbar gekennzeichnet und erzeugt Register-Einträge der alten Kampagne. | A |

### Massnahmen (MA)

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-MA-1 | Massnahme erfordert OE; Kampagne/Kategorie optional; Felder Beschreibung, Verantwortlichkeit, Zieltermin, Status. | A |
| AK-MA-2 | Jeder Statuswechsel erzeugt einen Historieneintrag. | A |
| AK-MA-4 | Mitarbeitenden-Freigabe zeigt nur bereits freigegebene Werte über den Offenlegungsdienst, Link widerrufbar, Schlüssel nicht in Server-Logs. | A |
| AK-MA-3 | Führung auf Bereich sieht Statusübersicht aller Massnahmen darunter, Teamleitung nur die eigenen; keine Auswertung «Massnahmen je Person». | A |

## 2. Nichtfunktionale Kriterien

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-NFR-1 | **Performance:** Organisationsauswertung (2 000 Befragungseinheiten, 25 Fragen, 8 Kampagnen) p95 < 2 s; Teilnahmeabgabe p95 < 300 ms bei 50 parallelen Abgaben. | A (Lasttest Gatling/k6) |
| AK-NFR-2 | **Skalierung:** Standardfreigabe für 2 000 Einheiten × 25 Fragen < 60 s. | A |
| AK-NFR-3 | **Sicherheit:** ASVS L2 Checkliste erfüllt; keine offenen kritischen/hohen Befunde aus SAST, Dependency-Scan, Container-Scan und externem Pen-Test vor Produktivsetzung. | A+R |
| AK-NFR-4 | **Barrierefreiheit:** WCAG 2.1 AA (axe ohne Verstösse + manuelle Screenreader-Prüfung Teilnahmeseite). | A+R |
| AK-NFR-5 | **Sprachen:** keine hartcodierten UI-Texte (Lint-Regel); DE vollständig. | A |
| AK-NFR-6 | **Betrieb:** Health/Ready/Metrics vorhanden; strukturierte Logs ohne personenbezogene oder Teilnahmedaten. | A |
| AK-NFR-7 | **Verfügbarkeit (Annahme):** 99 % zu Bürozeiten; RPO 24 h, RTO 8 h; Restore-Test dokumentiert. | R |
| AK-NFR-8 | **Wartbarkeit:** Testabdeckung Domäne ≥ 85 % Zeilen, Disclosure-Modul ≥ 95 % Zweige und Mutation-Score ≥ 80 %. | A |

## 3. Kriterien Architektur/Betrieb

| ID | Kriterium | Prüfung |
|---|---|---|
| AK-ARC-1 | Frische VM mit Docker: Installation nach Handbuch in < 60 min durch Person ausserhalb des Teams. | R |
| AK-ARC-2 | Jeder Push auf `main` durchläuft die Jenkins-Pipeline; Deployment in Produktion nur nach manueller Freigabe. | A+R |
| AK-ARC-3 | Upgrade von Version n auf n+1 mit Daten ohne manuellen Eingriff; Rückweg dokumentiert. | A |
| AK-ARC-4 | Backup → Restore in leere Umgebung → Kettenprüfung Audit + Invariantenjob grün; Register-Konsistenz gemäss AK-DS-13. | A |
| AK-ARC-5 | Organisationsspezifische Texte/Logos/Schwellen ausschliesslich über Konfiguration. | A+R |
| AK-ARC-6 | Build aus dem Repository ohne Internetzugriff auf proprietäre Dienste möglich (Artefakt-Mirror erlaubt); SBOM und Lizenzliste werden erzeugt; keine Copyleft-Abhängigkeit, die die Übergabe behindert (Review). | A+R |
| AK-ARC-8 | Ein Checkout auf einem Rechner mit nur Docker genügt für Build, alle Tests und lokalen Start (kein JDK/Node/Jenkins nötig). | A+R |
| AK-ARC-9 | Synthetischer Datensatz: ≥ 3 Value Streams, Teams 3–20 Personen inkl. < 5, ohne reale Personendaten. | A |
| AK-ARC-10 | Repository enthält keine Zugangsdaten (Secret-Scan in Pipeline und lokal). | A |
| AK-ARC-7 | Jede Repository-Abfrage filtert nach `tenant_id` (Architekturtest); Test mit zwei Mandanten zeigt keine Querzugriffe. | A |
