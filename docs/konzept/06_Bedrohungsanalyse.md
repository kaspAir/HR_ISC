# 06 – Erweiterte Bedrohungsanalyse: Differenzangriffe und Reidentifikation

Bezug: DS-02…05, DS-08…10, IAM-05/06/09, REP-12

## 1. Schutzziel

> Keine Person, die Ergebnisse sieht oder Systemzugang hat, soll die Antwort einer bestimmten
> teilnehmenden Person auf eine bestimmte Frage – oder die Tatsache, wie eine Teilmenge von weniger
> als k Personen geantwortet hat – erschliessen können.

Nicht Schutzziel (ausdrücklich, siehe Restrisiken): die Information, *ob* jemand teilgenommen hat,
gegenüber Personen, die die Teilnahme physisch beobachten.

## 2. Angreifermodell

| ID | Akteur | Fähigkeiten | Motivation |
|---|---|---|---|
| AK-1 | Neugierige Führungsperson | Alle Auswertungen und Exporte ihres Bereichs; kennt Teamzusammensetzung; kann freie Gruppen beantragen | wissen wollen, «wer» kritisch geantwortet hat |
| AK-2 | Mehrere Führungspersonen gemeinsam | Vereinigung ihrer Sichten/Exporte (unterschiedliche Berechtigungen) | wie AK-1 |
| AK-3 | Teilnehmende Insider | kennen eigene Antwort, ggf. Antworten von Kolleginnen/Kollegen | Neugier, Konflikt |
| AK-4 | Token-Verteilende | kennen Token↔Person-Zuordnung, können Tokens selbst verwenden | Kontrolle |
| AK-5 | Technische Administration / DBA | Lesezugriff auf DB, Logs, Backups; ggf. Echtzeitbeobachtung | Neugier, Fehlverhalten |
| AK-6 | Externer Angreifer | Netzwerkzugang, ggf. gestohlene Zugangsdaten | Datenabfluss |
| AK-7 | Analyst nach Reorganisation | Umgeschlüsselte und historische Sichten | Vergleich alt/neu |

## 3. Angriffskatalog

Bewertung: **W** = Wahrscheinlichkeit ohne Massnahme (h/m/n), **S** = Schaden (h/m/n).

### 3.1 Differenz- und Kombinationsangriffe (DS-03, DS-04)

| ID | Angriff | Beispiel | W/S | Massnahmen | Rest |
|---|---|---|---|---|---|
| T-01 | **Hierarchische Differenz** | Abteilung {A(8), B(7), C(3)} wird ausgewiesen, A und B auch; C (gesperrt) = Abteilung − A − B | h/h | Atomregel + sekundäre Sperrung in der Standardfreigabe (Dok. 07, §3) | keiner (beweisbar) |
| T-02 | **Freie Gruppe minus Hierarchie** | Gruppe {A, C} beantragt; C = {A,C} − A | h/h | Jede freie Gruppe wird gegen das globale Freigaberegister geprüft (Atomregel) | keiner (beweisbar) |
| T-03 | **Überlappende freie Gruppen** (Tracker) | {A,C}, {B,C}, {A,B} – alle ≥ k, Lösung des Gleichungssystems liefert C | h/h | Atomregel betrachtet alle Gruppen gemeinsam, nicht paarweise | keiner (beweisbar) |
| T-04 | **Kollusion verschiedener Berechtigter** (DS-05) | Führung 1 sieht Abteilung, Führung 2 sieht Teams A, B; zusammen: C | m/h | Register ist **global**, nicht je Benutzer; Freigabe unabhängig vom Betrachter | keiner (beweisbar) |
| T-05 | **Gleichgewichtung + Gewichtung** | gewichtetes und gleichgewichtetes Mittel über {A, C} mit verschiedenen n ergeben 2 Gleichungen → C | m/h | Gleichgewichtung nur über einzeln freigegebene Teams (Dok. 05 §2.2) | keiner (beweisbar) |
| T-06 | **Umgeschlüsselte Historie** (REP-11) | Alte Kampagne in neuer Struktur: neue Gruppen bilden Differenzen zu den alten | m/h | Umgeschlüsselte Gruppen werden Einträge im Register der **alten** Kampagne | keiner (beweisbar) |
| T-06b | **Kategorie-/Fragen-Kombination** | Kategoriewert minus übrige Fragen = gesperrte Frage | m/m | Kategoriewert nur, wenn alle Fragen freigegeben | keiner |
| T-06c | **Export-Kanal** | Export enthält mehr/andere Werte als UI | m/h | Export nutzt denselben Offenlegungsdienst; Paritätstests | gering (Implementierungsfehler) |

### 3.2 Angriffe, die die Mindestanzahl allein nicht abwehrt (DS-02)

| ID | Angriff | Beispiel | W/S | Massnahmen | Rest |
|---|---|---|---|---|---|
| T-07 | **Sybil / Scheinteilnehmende** | Teamleitung verteilt nur 1 echtes Token, füllt 4 selbst aus → n = 5, echte Antwort = Gesamt − eigene | m/h | Ausgegebene Tokenzahl für Teilnehmende sichtbar; Warnung Tokens > Teamgrösse; empfohlene Verteilung durch Dritte; Audit der Token-Erzeugung; optional SoD (E-05) | **R-01** |
| T-08 | **Insider-Wissen (k−1 Bekannte)** | 4 von 5 tauschen ihre Antworten aus → 5. Antwort folgt | n/m | nicht technisch verhinderbar; höheres k für sensible Fragen konfigurierbar | **R-02** |
| T-09 | **Homogenität / Einstimmigkeit** | Alle 5 antworten «1» → Mittel 1.0 offenbart jede Einzelantwort | m/m | Verteilung erst ab `k_dist` (Standard 10) gezeigt; aber der Mittelwert 1.0 bzw. 5.0 bleibt verräterisch | **R-03** |
| T-10 | **Eigene Antwort als Hintergrundwissen** | Teilnehmende mit n = 5 kennen eigene Antwort und damit die Summe der übrigen 4 | h/n | als systemimmanent akzeptiert; Kommunikation | **R-02** |
| T-11 | **Zeitliche Differenz zwischen Wellen** | Team identisch bis auf eine neue Person; Veränderung zwischen Q1 und Q2 «gehört» ihr | m/m | Keine exakte Rekonstruktion möglich, da auch übrige Antworten variieren; Hinweis «Zusammensetzung geändert» wenn bekannt; Mindestdifferenz | **R-04** |
| T-12 | **Parallele Kampagnen** | Gleiche Frageversion in zwei Kampagnen gleicher Periode mit überlappenden Teilnehmenden | n/m | Warnung bei Planung überlappender Kampagnen gleicher Frageversion in derselben Periode | **R-05** |
| T-13 | **Fragen nach Personenmerkmalen** | Zusatzfrage «Ich arbeite Teilzeit» → Teilgruppenbildung | m/h | Blockierende Prüfung + Freigabe Datenschutz (Dok. 03 §4); keine Filterung nach Antworten | gering |

### 3.3 Angriffe auf Erhebung und Infrastruktur

| ID | Angriff | W/S | Massnahmen | Rest |
|---|---|---|---|---|
| T-14 | **Live-Beobachtung** während Laufzeit (Teilnehmerzahl/Zwischenergebnis ändert sich nach Abgabe einer bekannten Person) | h/h | Keine Zwischenergebnisse, nur Schwellenindikator (DS-08, E-09) | gering |
| T-15 | **DB-Beobachtung durch Admin** (AK-5): Zähler vor/nach einer Abgabe vergleichen → komplettes Antwortprofil einer Abgabe, zusammen mit Wissen «wer gerade abgegeben hat» | n/h | Keine Zeitstempel/IP; DB-Rolle der Teilnahme-Komponente getrennt; DB-Zugriffe der Betriebsrolle protokolliert; Organisatorisch: Verpflichtung, Vier-Augen bei DB-Zugriff | **R-06** |
| T-16 | **Logs / Token in URL** | m/h | Token im URL-Fragment; Teilnahme-Endpunkte loggen keine Request-Bodies; Proxy-Logging für `/t/` deaktiviert (Betriebshandbuch) | gering |
| T-17 | **Token↔Person-Liste** bei Verteilenden (AK-4) + Token-Status «verwendet» | m/m | Kein Zeitstempel; Verteilende erfahren über das System nicht, welche Tokens verwendet wurden (Status nur aggregiert sichtbar) | gering (nur Teilnahme, nicht Antwort) |
| T-18 | **Reihenfolge-/Timing-Seitenkanäle** (Antwortzeit, Netzwerk) | n/m | Abgabe als ein Request am Ende; keine Teilspeicherung auf dem Server (Entwurf bleibt im Browser) | gering |
| T-19 | **Backups** mit Zählerständen zu verschiedenen Zeitpunkten → Differenz zweier Backups während Laufzeit | n/m | Backups sind wie DB-Zugriff zu behandeln; Verschlüsselung, Zugriffsprotokoll; Aufbewahrung begrenzt | **R-06** |
| T-20 | **Ausnutzung von Berechtigungsfehlern** (IDOR, fehlende Prüfung) | m/h | Default-Deny, zentrale Prüfung, Architekturtests, Berechtigungsmatrix-Tests, Pen-Test | gering |
| T-21 | **Externe Kompromittierung** | n/h | ASVS L2, Patching, MFA, Netzwerksegmentierung; Daten selbst sind anonyme Aggregate | gering |
| T-22 | **Probe-Angriff auf Gruppenablehnung**: wiederholtes Beantragen von Gruppen, um aus Ablehnungen n-Werte abzuleiten | m/n | Ablehnung enthält keine n-Angaben; Rate-Limit; Anträge protokolliert und durch Datenschutz genehmigt | gering (n sind wenig sensibel) |
| T-23 | **Missbrauch als Leistungscontrolling** (MA-05) | m/h | Keine Rankings, keine personenbezogenen Kennzahlen, Nutzungsbedingungen, Revision | **R-07** |

## 4. Bewertung der Untersuchungsbereiche nach DS-05

| Bereich | Analyse | Ergebnis |
|---|---|---|
| Überlappende Auswertungsgruppen | T-02, T-03 | Durch Atomregel vollständig abgedeckt; Preis: Ablehnung mancher Gruppen. |
| Historische Vergleiche | T-06, T-11 | Exakte Differenz innerhalb einer Kampagne abgedeckt; statistische Inferenz über Wellen bleibt Restrisiko R-04. |
| Organisatorische Veränderungen | T-06 | Schnappschuss + Register je Kampagne. |
| Exporte | T-06c | Gleicher Dienst, Paritätstest, Protokollierung. |
| Unterschiedliche Berechtigungen | T-04 | Globales Register: Freigabe ist betrachterunabhängig. |

## 4a. Vertiefung v0.2

Die PO-Prüfaufträge (Einstimmigkeit, ganzzahlige Skalen, Kennzahl-Kombination, Sperrstatus,
Teilnahmedifferenz, Sybil, technische Zugriffe inkl. WAL/Backups, Historie/Überlappung, Exporte)
sind in [Dokument 16](16_Vertiefte-Offenlegungsanalyse.md) untersucht. Die dort gezeigten
Gegenbeispiele (z. B. §2.3) belegen, dass «keiner (beweisbar)» in §3.1 nur für die **lineare**
Rekonstruktion gilt; ganzzahlige Inferenz wird durch Regel H adressiert.

## 5. Restrisiken

Siehe [Dokument 14](14_Register-Entscheidungen-Annahmen-Risiken.md), Abschnitt «Restrisiken» (R-01…R-12).
