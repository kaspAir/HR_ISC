# 16 – Vertiefte Offenlegungsanalyse (Umsetzung Review v0.1, Ziffer 4)

Bezug: Review PO zu v0.1 (Ziffer 4), E-17, E-19, E-26, E-27, DS-02…10
Status: Konzept v0.2. Die Offenlegungsalgorithmen werden **nicht** in Inkrement 1 implementiert.

## 1. Präzisierung der Garantie (P4)

Die Atomregel liefert eine **lineare** Garantie. Sie ist nicht gleichbedeutend mit Anonymität.

**Angreifermodell L (für Satz 1):**

- Kennt alle je freigegebenen Werte aller Benutzer und aller Kanäle, also UI, Export, API und Mitarbeitenden-Freigabe (Kollusion vollständig angenommen).
- Kennt die Struktur und die Teamgrössen.
- Rechnet beliebige **Linearkombinationen**: Summen, Differenzen, Gleichungssysteme.
- Hat **kein** Hintergrundwissen über einzelne Antworten.
- Hat **keine** Scheinteilnahmen erzeugt.
- Hat **keinen** technischen Zugriff auf DB, WAL, Backups oder Logs.

**Nachgewiesene Aussage (ersetzt die «Folgerung» in Dok. 07 §2):**

> Unter Modell L und der Atomregel ist für keine Teilmenge U von Befragungseinheiten mit
> 0 < n_U < k die Summe oder das Histogramm von U als Linearkombination freigegebener Werte
> darstellbar.

**Ausdrücklich nicht nachgewiesen:**

| Lücke | Warum die Atomregel nicht genügt |
|---|---|
| Ganzzahlige/possibilistische Inferenz | Histogramme sind nichtnegative Ganzzahlen auf einer beschränkten Skala. Ist ein Atom-Histogramm einstimmig, sind *alle* Teilmengen bestimmt, auch gesperrte Kleinstteams. Mittelwerte nahe den Skalenenden legen das Histogramm fest (n = 5, Mittel 1.2 ⇒ genau {1:4, 2:1}). |
| Kombination von Kennzahlen | n, gerundetes Mittel, SD, Verteilung und Top-2 zusammen schränken die möglichen Histogramme stark ein. Bei n < 10 ergibt ein auf 0.1 gerundetes Mittel bereits die **exakte** Summe. |
| Probabilistische Inferenz | Ein Ergebnis «4 von 5 sehr negativ» macht für jede Person ein negatives Votum hochwahrscheinlich. |
| Hintergrundwissen, Scheinteilnahmen, technischer Zugriff | Ausserhalb von Modell L, siehe §2.6 und §2.7. |

Dokument 07 wird entsprechend angepasst. Rundung ist **nie** Teil einer Garantie, sie wird aber im
Ableitungsmodell (§3) als Intervall berücksichtigt.

## 2. Untersuchung der neun Prüfaufträge

### 2.1 Einstimmige Antworten

**Befund:** Einstimmigkeit in einer exponierten Einheit offenbart die Antwort jedes Mitglieds. Das betrifft auch gesperrte Teams innerhalb dieser Einheit.

**Befund:** Eine **ergebnisabhängige Sperrung** (sperren, *weil* einstimmig) leckt selbst:
- Je Frage sperren (E-17) bei sonst sichtbarem n ≈ 7 verrät praktisch «diese Frage war einstimmig».
- Wegen des Ableitungsproblems (§2.3) müsste die Sperrung zudem sekundär abgesichert werden.

**Folgerung:** Einstimmigkeit nicht durch Sperren, sondern primär durch **ergebnisunabhängige
Ausweisungsstufen** und **Kappung** verbergen. Ergebnisabhängige Verweigerung nur als seltene
Rückfallebene. Das ist Regel H in §3.

### 2.2 Begrenzte ganzzahlige Skalenwerte

**Befund:** Für n Antworten auf {1..5} gibt es C(n+4, 4) Histogramme (n = 5: 126; n = 9: 715). Zusammen mit Summe, Quadratsumme und Teilsummen bleiben oft nur wenige übrig, manchmal genau eines.

**Folgerung:** Die Prüfung muss die **Menge der verträglichen Histogramme** betrachten, nicht nur den
Zeilenraum. Für kleine Atome (n < k_dist) ist das per Aufzählung exakt und billig (≤ 715 Kandidaten
je Atom). Für Kombinationen mehrerer Atome kommt ein ganzzahliger Constraint-Solver zum Einsatz.

### 2.3 Kombination von Kennzahlen

**Befund (Gegenbeispiel):** D = A ∪ B mit n_A = n_B = 5.
- Das Histogramm von D ist mit n = 10 freigegeben: {1:5, 5:5}.
- Das Mittel von A ist freigegeben: 1.0.
- Ergebnis: A ist «alle 1», B ist «alle 5».

Beide Freigaben halten die Atomregel ein (Atome A und B mit je n = 5).

**Folgerung:** Kennzahlen werden in **Stufen** freigegeben. Jede Stufe hat ihre eigene Atomregel
(Regel H1/H2). Die Stufen werden zusätzlich gemeinsam über das Ableitungsmodell geprüft (H4).

### 2.4 Sperrstatus und unterschiedliche Fehlermeldungen

**Befund:** Getrennte Meldungen für primäre und sekundäre Sperrung oder für «Gruppe abgelehnt» verraten n-Bereiche oder Ergebniseigenschaften. Dasselbe gilt für unterschiedliche HTTP-Codes, Antwortlängen und Antwortzeiten.

**Folgerung (ändert Dok. 07 §6):** Es gibt nur **einen** Status «nicht ausgewiesen (Datenschutz)».
- Kein Sperrgrund, gleiche Struktur und Länge der API-Antwort, gleicher HTTP-Status.
- Abgelehnte Gruppenanfragen erhalten eine einheitliche Meldung.
- Tests prüfen, dass die Antworten byte-identisch sind.

Die Unterscheidung bleibt **intern** für Datenschutzverantwortung und Revision protokolliert.

### 2.5 Differenzangriffe auf Teilnahmezahlen

**Befund:** Wenn Teilnahmezahlen je Team veröffentlicht werden, sind sie per Differenz exakt ableitbar. Dazu gehören die Rücklaufquote und die Anzahlen für «nicht beurteilbar» und «fehlend».

**Folgerung:** Teilnahmezahlen (B) und Rücklauf werden **nur für freigegebene Gruppen** ausgewiesen. Sie unterliegen derselben Atomregel, und B_A ≥ n_A ≥ k gilt automatisch. Für gesperrte Teams wird keine Teilnahmezahl gezeigt, auch nicht «< k».
- Die Zahl **ausgegebener** Tokens (T) gilt als nicht schutzbedürftig. Sie bleibt für Teilnehmende sichtbar (Sybil-Transparenz).
- R-08 wird damit von «akzeptiert» auf «weitgehend behoben» gesenkt. Restinformation bleibt die Teilnahmezahl auf Atomebene.

### 2.6 Künstliche Teilnahmen (Sybil)

**Befund:** Wer mehrere Tokens besitzt, kann k−1 bekannte Antworten einspeisen und eine reale Antwort isolieren. Kein statistisches Verfahren erkennt das zuverlässig.

**Massnahmen:**

| Nr. | Massnahme | Wirkung |
|---|---|---|
| a | E-05: Tokenausgabe und Ergebniszugriff für dieselbe Einheit sind unvereinbar (SoD-5). Standardmässig aktiv. Abweichung nur mit protokollierter organisatorischer Freigabe. | Ab Inkrement 1 im Berechtigungsmodell |
| b | Obergrenze der Tokens je Einheit = Obergrenze des Grössenbands + 10 %. Mehr Tokens nur mit Datenschutzfreigabe. | |
| c | Tokenpakete werden nur einmal ausgegeben. Jede Ausgabe wird protokolliert: wer, wie viele, wann. | |
| d | Die ausgegebene Tokenzahl ist auf der Teilnahmeseite sichtbar. | |

**Rest R-01:** Kollusion zwischen Tokenverteilung und Ergebnisempfang. Ebenso Personen, die sich fremde Tokens beschaffen.

### 2.7 Privilegierte technische Zugriffe (DB, WAL, Backups)

**Befund:** Jede Abgabe als eigene Transaktion mit Zählererhöhungen hinterlässt Spuren, auch ohne Spalte für einen Zeitstempel:
- Im WAL steht die Abgabe mit Commit-Zeitpunkt.
- In den Tabellenseiten bleiben alte Tupelversionen bis zum VACUUM erhalten.
- In jedem Backup ist der jeweilige Zählerstand enthalten.

Wer Zugriff hat, sieht damit das vollständige Antwortprofil einer Abgabe samt Zeitpunkt.

**Varianten (neue Entscheidung E-26):**

| Variante | Beschreibung | Schutz gegen DBA | Konflikt |
|---|---|---|---|
| A – Sofortzähler | wie v0.1 | keiner | – |
| B – Verschlüsselter Eingangspuffer | Abgabe wird hybrid verschlüsselt als Blob gespeichert. Der Kampagnenschlüssel liegt **ausserhalb der DB** (Secret Store, getrennte Verwahrung). Es gibt weder eine laufende Nummer noch einen Zeitstempel. Bei Abschluss: entschlüsseln, je Team mischen, in einem Batch zu Zählern verbuchen, Blobs löschen, VACUUM, Schlüssel vernichten (Crypto-Erasure). | hoch, solange DB- und Schlüsselzugriff getrennt sind | Während der Laufzeit existieren **verschlüsselte** Einzelabgaben. E-01 ist formal neu zu entscheiden. |
| C – Batch im Speicher | Abgaben im RAM puffern, ab b je Team verbuchen | mittel | Datenverlust bei Absturz; nicht empfohlen |

**Empfehlung:** Variante B. Laufende Ergebnisse sind ohnehin verboten (E-09), Zähler werden also erst
nach Abschluss gebraucht. Der Schutz hängt an der Trennung von DB- und Schlüsselverwahrung. Diese
Trennung ist eine Betriebsanforderung.

**Rest R-06 (reduziert):**
- Wer DB und Schlüssel hat, sieht weiterhin Einzelabgaben.
- Ohne Schlüssel bleibt im WAL sichtbar, *dass* und *wann* ein Token verwendet wurde. Das betrifft nur die Teilnahme, nicht den Inhalt.

### 2.8 Historische und überlappende Auswertungen

**Innerhalb einer Kampagne:**
- Überlappende Gruppen, gespeicherte Gruppen und umgeschlüsselte Sichten sind Einträge im Register derselben Kampagne.
- Sie sind damit durch die Atomregel und Regel H abgedeckt.

**Über Kampagnen hinweg:**
- Antworten sind nicht verknüpfbar, die Differenzen sind daher nicht exakt.
- Bei stabiler Zusammensetzung sind aber Panel-Schlüsse möglich. Beispiel: Team unverändert bis auf eine neue Person, und das Mittel sinkt stark.
- Das bleibt Rest R-04.
- Massnahme: Hinweis «Zusammensetzung geändert» und Mindestdifferenz.
- Ausbaustufe: Δ-Werte für Gruppen unter k_dist nicht ausweisen.

**Gespeicherte, wiederkehrende Gruppen (MVP):** Sie werden in jeder Kampagne einzeln geprüft. Ist eine Gruppe in Kampagne 1 freigegeben und in Kampagne 2 abgelehnt, entsteht keine Lücke.

### 2.9 Kombination von Daten aus mehreren Exporten

**Befund:** Exporte enthalten nur freigegebene Werte, die Kombination ist also durch das globale Register abgedeckt. Zwei Gefahren bleiben:
- Exporte mit **unterschiedlicher Genauigkeit**: Ein Export mit zwei Nachkommastellen neben einer UI mit einer Stelle verengt die Intervalle.
- Exporte, die **vor einer Wiederherstellung** erzeugt wurden (siehe §4).

**Folgerung:**
- Eine einzige Darstellungsgenauigkeit für alle Kanäle (Paritätstest).
- Jeder Export trägt Register-IDs und die Version der Regeln.
- Das Ableitungsmodell (H4) rechnet immer mit der Vereinigung aller Kanäle.

## 3. Regel H – Vorschlag zur Freigabe (E-19)

| Nr. | Regel | Art |
|---|---|---|
| **H1 Ausweisungsstufen** | **Stufe M** (Mittel): n ≥ k. Gezeigt werden Mittelwert (gekappt, H3) und n. **Stufe V** (Verteilung): n ≥ k_dist (Standard 10). Hinzu kommen Verteilung, SD, Top-2 sowie die Anzahlen «nicht beurteilbar» und «fehlend». | ergebnisunabhängig |
| **H2 Zwei Atomregeln** | Register je Stufe: F_M und F_V. Atome von F_M müssen ≥ k haben, Atome von F_V ≥ k_dist. Algorithmus A/B laufen je Stufe. | ergebnisunabhängig |
| **H3 Kappung** | In Stufe M wird das Mittel innerhalb von [1.5; 4.5] auf eine Dezimale gezeigt. Werte ausserhalb erscheinen als «≤ 1.5» bzw. «≥ 4.5». | ergebnisunabhängig in der Regel, Anzeige wertabhängig |
| **H4 Ableitungsprüfung** | Vor jeder neuen Freigabe wird über **alle** Stufen und Kanäle hinweg die Menge der verträglichen Histogramme jedes Teams bestimmt. Ausgangspunkt: angezeigte Werte als Intervalle, n, Verteilungen. Eine Freigabe wird verweigert, wenn danach für ein Team mit n_t > 0 **ein Wert für alle Mitglieder erzwungen** ist (erzwungene Einstimmigkeit), d. h. min c_t(v) = n_t. | ergebnisabhängig, Rückfallebene |
| **H5 Einheitlicher Status** | §2.4 | – |
| **H6 Teilnahme nur auf freigegebenen Gruppen** | §2.5 | – |

**Begründung:**
- H1 bis H3 verhindern die häufigen Fälle ohne ergebnisabhängige Sperrung. Einstimmigkeit in Stufe M ist nicht sichtbar: Es gibt keine SD und keine Verteilung, Extremwerte sind gekappt, und ein Mittel 3.0 ist mit vielen Histogrammen verträglich.
- H2 schliesst das Gegenbeispiel aus §2.3 weitgehend: Verteilungen gibt es nur für Atome ≥ 10.
- H4 fängt die verbleibenden Kombinationsfälle ab, zum Beispiel Differenzen von Mitteln, die exakte Summen eines kleinen Atoms ergeben.

**Auswirkung auf kombinierte Auswertungen:**
- Freie Gruppen und Hierarchie teilen sich die Register F_M und F_V. Jede zusätzliche Gruppe verkleinert die Atome und erhöht die Verweigerungsrate. Das wird in TS-DS-6 gemessen.
- H4-Verweigerungen sind selten und verraten nur «irgendein Team wäre einstimmig bestimmt». Sie verraten nicht, welches Team und welcher Wert.

**Restrisiken trotz Regel H:**
- Einstimmigkeit in Gruppen ≥ k_dist wird gezeigt. Das wird als Gruppenaussage akzeptiert, die Wahrscheinlichkeit ist bei n ≥ 10 gering.
- Probabilistische Schlüsse wie «fast alle negativ» bleiben möglich.
- H4-Verweigerungen tragen eine Restinformation.

Erfasst als R-03 (präzisiert) und R-13 (neu).

> **Entscheidung E-19 (Vorschlag zur Freigabe):** Regel H1–H6 für das MVP.
> Die Parameter k_dist = 10 und die Kappungsgrenzen 1.5/4.5 sind je Kampagne eingefroren.

## 4. Freigaberegister nach Backup und Restore (E-27)

**Problem:**
- Eine Wiederherstellung auf einen früheren Stand löscht Register-Einträge, obwohl die betroffenen Ergebnisse schon gesehen oder exportiert wurden. Spätere Freigaben könnten dann zusammen mit diesen «vergessenen» Werten Differenzen öffnen.
- Zusätzlich gelten bei laufenden Kampagnen bereits verwendete Tokens wieder als offen. Das ermöglicht Doppelabgaben.

**Konzept:**

1. **Determinismus:** Die Standardfreigabe (Algorithmus A) ist eine reine Funktion von Schnappschuss, Zählern, Regelversion und Vorrangregel. Sie lässt sich nach einem Restore exakt neu berechnen.
2. **Externes Freigabe-Journal:**
   - Jede nicht deterministische Freigabe wird **vor** der Auslieferung des Ergebnisses in ein append-only Journal **ausserhalb der Datenbank** geschrieben. Das betrifft freie, gespeicherte und umgeschlüsselte Gruppen sowie Mitarbeitenden-Freigaben.
   - Das Journal liegt auf separatem Speicher mit eigener Sicherung, z. B. WORM-Ablage oder Objektspeicher mit Object Lock.
   - Es ist hash-verkettet und nutzt denselben Mechanismus wie die Audit-Verankerung (E-08).
3. **Sperrmodus nach Restore:**
   - Beim Start vergleicht die Anwendung den Kettenkopf des Registers in der DB mit dem Kopf des externen Journals.
   - Weichen sie ab, startet die Anwendung im Modus «Ergebnisse gesperrt».
   - Erst wenn die fehlenden Einträge aus dem Journal nachgespielt sind (Rehydrierung) und die Invariantenprüfung grün ist, werden Ergebnisse wieder ausgeliefert.
4. **Laufende Kampagnen nach Restore:** Es wird eine Entscheidung je Kampagne erzwungen, entweder «fortsetzen mit Risiko Doppelabgabe» oder «Kampagne neu starten». Mit Variante B (E-26) gehen Abgaben zwischen Backup und Restore verloren, das ist transparent zu kommunizieren.
5. **Restore-Test** (AK-ARC-4 erweitert): Backup erstellen → Freigabe einer Gruppe → Restore → die Anwendung muss im Sperrmodus starten → Rehydrierung → das Register enthält die Gruppe.

**Restrisiko R-14:** Totalverlust von DB **und** Journal. Gegenmassnahme: getrennte Aufbewahrungsorte. Als Notfallregel bleiben alle Kampagnen ohne vollständiges Register gesperrt, bis die Datenschutzverantwortung entscheidet.

## 5. Erweiterung des Angreifer-Simulators (ersetzt Dok. 12 TS-DS-2 teilweise)

| Test | Methode | Prüft |
|---|---|---|
| TS-DS-2 Zeilenraum (beibehalten) | exakte rationale Gauss-Elimination | lineare Garantie (§1) |
| TS-DS-7 Ganzzahlige Ableitung | CP-SAT (OR-Tools, Apache-2.0). Variablen sind c_t(v) ≥ 0 mit Σ_v c_t(v) = n_t. Alle angezeigten Werte werden als Intervall-Nebenbedingungen modelliert: gerundetes Mittel, Kappung, gerundete Anteile; SD durch Aufzählung der Summe linearisiert. Je Team und Wert wird min c_t(v) bestimmt. | Fehlschlag, wenn für ein Team min c_t(v) = n_t (erzwungene Einstimmigkeit). Zusätzlich wird ein Mass für Teiloffenlegung berichtet. |
| TS-DS-8 Vollständige Enumeration | Kleinstfälle: ≤ 3 Teams, n_t ≤ 5, Skala 1–5. Alle Histogrammkombinationen werden aufgezählt (≤ 126³ ≈ 2 Mio.). | Kreuzvalidierung von TS-DS-7 (gleiche Antwort beider Verfahren) |
| TS-DS-9 Kanal- und Exportkombination | Simulierte Benutzer mit verschiedenen Scopes exportieren. Die Exporte werden vereinigt und in TS-DS-2/7 eingespeist. | Kollusion, Parität |
| TS-DS-10 Teilnahmedifferenz | Teilnahmezahlen in die Modelle aufnehmen | H6 |
| TS-DS-11 Statusgleichheit | Antworten für die Fälle «gesperrt wegen n», «sekundär», «H4», «Gruppe abgelehnt» | byte-identische API-Antworten, gleicher Statuscode |
| TS-DS-12 Restore | Szenario nach §4.5 | Sperrmodus, Rehydrierung |
| TS-DS-6 Realismus (erweitert) | Synthetische Teamgrössen 3–20, Rücklauf 30–100 %, schiefe Antwortverteilungen | Verweigerungs- und Sperrraten je Regelvariante |

**Eignung:**
- Die vollständige Enumeration ist als **Orakel** geeignet, aber nur für Kleinstfälle (exponentiell).
- CP-SAT ist für realistische Prüffälle geeignet. Es kommt auch für H4 im Produktivcode in Frage (offener Architekturpunkt; Alternative: Enumeration je Atom bei n < k_dist).
- Lineare Algebra bleibt als schnelle erste Stufe erhalten.
- Kein einzelnes Verfahren gilt als alleiniger Nachweis.
