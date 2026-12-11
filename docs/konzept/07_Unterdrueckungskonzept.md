# 07 – Datenschutzgerechte Unterdrückung von Auswertungen (Offenlegungskonzept)

Bezug: DS-01…10, REP-03, REP-10, REP-11, REP-12, ORG-07
Dieses Dokument ist zugleich das in **DS-10** geforderte überprüfbare Konzept.

## 1. Architekturprinzip: Ein Offenlegungsdienst, ein globales Register

```
 UI ──┐
 Export ──┼──> Reporting-API ──> AuthorizationService ──> DisclosureService ──> Histogramme (nur hier lesbar)
 API ──┘                         (darf diese Person?)      (darf das überhaupt jemand?)
                                                                  │
                                                                  └── Freigaberegister (append-only, global je Kampagne × Frageversion)
```

- Nur der `DisclosureService` darf `answer_counter` lesen (DB-Rechte der Reporting-Rolle + Architekturtest).
- Jede Ergebnisanfrage ist eine Anfrage nach dem Aggregat einer **Gruppe G** (Menge von Umfragen) für eine **Frageversion q**.
- Die Freigabeentscheidung ist **unabhängig vom anfragenden Benutzer** (Schutz gegen Kollusion, T-04).
- Was einmal freigegeben wurde, bleibt freigegeben (Register ist append-only); neue Freigaben dürfen
  mit den bestehenden zusammen keine Lücke reissen.

## 2. Formales Modell und Garantie

**Gegeben:** Kampagne c, Frageversion q, Menge der Umfragen (Blätter) L. Für jedes `s ∈ L` das
Histogramm `h_s` und die gültige Anzahl `n_s`. Für `U ⊆ L`: `h_U = Σ_{s∈U} h_s`, `n_U = Σ_{s∈U} n_s`.

**Register:** `F ⊆ 2^L` = Menge der freigegebenen Gruppen. Freigabe von G macht (höchstens) `h_G` bekannt.
Alle angezeigten Kennzahlen (Mittel, SD, Top-2, Verteilung, n) sind Funktionen von `h_G`.

**Atome:** `s ~ s' :⇔ ∀ G ∈ F: (s ∈ G ⇔ s' ∈ G)`. Die Äquivalenzklassen heissen Atome.
Ein Atom ist *exponiert*, wenn es in mindestens einer Gruppe von F liegt.

**Atomregel (Invariante):** Für jedes exponierte Atom A gilt `n_A = 0` oder `n_A ≥ k`.

**Satz 1 (Informationsschranke).** Sämtliche freigegebenen Daten – und damit alles, was daraus durch
beliebige Rechnung (Differenzen, Linearkombinationen, Gleichungssysteme) folgt – sind eine Funktion
der Atom-Histogramme `(h_A)` der exponierten Atome.
*Beweis:* Jede Gruppe G ∈ F ist disjunkte Vereinigung von Atomen (ein Atom liegt per Definition
ganz in G oder ganz ausserhalb). Also `h_G = Σ_{A⊆G} h_A`. ∎

**Folgerung (Schutzwirkung, präzisiert in v0.2 – siehe Dok. 16 §1).** Unter dem Angreifermodell L
(alle Freigaben aller Benutzer und Kanäle, beliebige **lineare** Rechnung, kein Hintergrundwissen,
keine Scheinteilnahmen, kein technischer Zugriff) ist für keine Teilmenge U mit `0 < n_U < k` deren
Summe oder Histogramm als Linearkombination freigegebener Werte darstellbar. Insbesondere ist kein
gesperrtes Einzelergebnis durch Subtraktion rekonstruierbar (DS-04).

**Nicht** abgedeckt: ganzzahlige/possibilistische Inferenz (ein einstimmiges Atom legt alle seine
Teilmengen offen), Kombination mehrerer Kennzahlen, probabilistische Schlüsse. Dafür gilt Regel H
(Dok. 16 §3). Die Atomregel ist Grundlage, **nicht** umfassender Anonymitätsnachweis.

**Satz 2 (Hierarchie).** Ist F *laminar* (je zwei Gruppen disjunkt oder ineinander enthalten – das
ist bei Baumknoten der Fall), so sind die exponierten Atome genau die **Residuen**
`R(x) = L(x) \ ⋃{ L(y) : y ∈ F, y echter Nachfahre von x }` der freigegebenen Knoten x.
*Beweis:* Standard für laminare Familien; jedes Blatt gehört zum Residuum des kleinsten freigegebenen
Vorfahren. ∎

**Satz 3 (Gleichgewichtung).** Der gleichgewichtete Mittelwert `x̄^eq_G` über G\* (nur einzeln
freigegebene Umfragen) ist eine Funktion exponierter Atom-Histogramme.
*Beweis:* `{s} ∈ F` ⇒ `{s}` ist ein eigenes Atom. ∎
*Gegenbeispiel ohne die Einschränkung:* Atom {A, C} mit `n_A = 2, n_C = 4` (zusammen 6 ≥ 5).
Gewichtet ist `(S_A + S_C)/6` bekannt, gleichgewichtet `(S_A/2 + S_C/4)/2`. Zwei unabhängige
Gleichungen ⇒ `S_A` und damit der Mittelwert eines 2er-Teams ist offengelegt. Deshalb die Regel.

**Grenzen der Garantie (ausdrücklich):** Die Garantie ist eine Aussage über *Aggregate* von ≥ k Antworten.
Sie schützt nicht gegen: Scheinteilnehmende (T-07), Insiderwissen (T-08/T-10), Einstimmigkeit
innerhalb eines Atoms (T-09), Inferenz über Kampagnen hinweg (T-11/T-12), DB-Beobachtung (T-15).
Siehe Restrisiken R-01…R-06.

## 3. Algorithmus A – Standardfreigabe bei Kampagnenabschluss (hierarchisch)

Läuft deterministisch je Frageversion q beim Übergang «Geschlossen → Ausgewertet». Innere Knoten,
die selbst Befragungseinheit sind, erhalten ein virtuelles Blatt «direkt zugeordnet».

```
standardfreigabe(Baum, q, k):
  F := ∅
  für jeden Knoten x in Postorder (Kinder vor Eltern; Geschwister nach ID sortiert):
    wenn x ist Blatt:
      wenn n(x) ≥ k: F := F ∪ {x}                       # primäre Sperrung sonst
    sonst:
      schleife:
        R := Residuum(x, F)
        wenn n(R) = 0 oder n(R) ≥ k: verlasse schleife
        C := maximale Elemente von { y ∈ F : y echter Nachfahre von x }
        wenn C = ∅: verlasse schleife                      # x selbst zu klein
        y* := argmin_{y∈C} (n(y), y.id)                    # kleinste freigegebene Untergruppe
        F := F \ {y*}                                      # sekundäre Sperrung
      wenn n(x) ≥ k und (n(R) = 0 oder n(R) ≥ k): F := F ∪ {x}
  danach: registrierte Auswertungsgruppen in Registrierungsreihenfolge mit Algorithmus B prüfen
  F ins Register schreiben
```

**Korrektheit:** Entfernen von y\* verschiebt nur das Residuum von y\* in das Residuum von x
(zwischen y\* und x liegt kein freigegebener Knoten, da y\* maximal ist). Andere Residuen bleiben
unverändert. x wird nur mit Residuum 0 oder ≥ k freigegeben. Nach Satz 2 gilt die Atomregel. Die
Schleife terminiert, da F streng schrumpft.

**Beispiel:** Abteilung {A(8), B(7), C(3)}, k = 5. Blätter: A, B frei, C primär gesperrt.
Abteilung: R = {C}, n = 3 → kleinste freigegebene Untergruppe B wird sekundär gesperrt → R = {B, C},
n = 10 → Abteilung frei. Ergebnis: Abteilung (18) und A (8) sichtbar; B, C nicht.
Ohne sekundäre Sperrung wäre C = Abteilung − A − B.

> **Entscheid E-16 (PO, v0.2):** Aggregat-Vorrang ist Standard. Die Vorrangregel ist konfigurierbar
> (Aggregat-Vorrang | Team-Vorrang) und wird bei Veröffentlichung der Kampagne eingefroren.
> Bei Team-Vorrang wird statt der kleinsten Untergruppe der Knoten x selbst nicht freigegeben; das
> Residuum wandert zum Elternknoten (dort gleiche Prüfung). Planungswarnung bleibt (Dok. 03 §4).

> **Entscheid E-17 (PO, v0.2):** Sperrung grundsätzlich **je Frage**. Unvollständige Kategorien und
> eingeschränkte Vergleichbarkeit werden transparent gekennzeichnet. Hinweis: Wegen je Frage
> unterschiedlicher Sperrmuster ist ergebnisabhängige Sperrung besonders leckanfällig; deshalb
> setzt Regel H primär auf ergebnisunabhängige Ausweisungsstufen (Dok. 16 §3).

## 4. Algorithmus B – Prüfung einer zusätzlichen Gruppe (frei, registriert oder umgeschlüsselt)

```
pruefe_gruppe(G, q, F, k):
  wenn n(G) < k: ablehnen («zu wenige Antworten»)
  F' := F ∪ {G}
  bilde Atome von F' (Partition der Blätter nach Zugehörigkeits-Bitvektor; Hash-Gruppierung)
  für jedes exponierte Atom A: wenn 0 < n(A) < k: ablehnen («würde andere Ergebnisse gefährden»)
  sonst: G ins Register aufnehmen (append-only), annehmen
```

- Aufwand O(|L| · |F'|); bei 2 000 Blättern und 10 000 Registereinträgen im Millisekundenbereich.
- Änderungen am Register einer Kampagne werden serialisiert (DB-Advisory-Lock je Kampagne).
- Bereits freigegebene Gruppen werden **nie** nachträglich gesperrt (wären ohnehin schon bekannt);
  deshalb wird die neue Gruppe abgelehnt, nicht eine alte entzogen.
- **Freie Gruppen** (ORG-07/REP-03) sind **MVP-Bestandteil** (Review v0.1). Sie werden als
  `analysis_group` beantragt, von der Datenschutzverantwortung genehmigt (E-21, entschieden) und
  können als **gespeicherte, wiederkehrende Gruppen** in jeder Kampagne erneut – jeweils einzeln –
  geprüft werden. Teams aus verschiedenen OE desselben Mandanten sind zulässig, sofern der
  Antragsteller für alle Teams `RESULT_READ` besitzt. Vor Kampagnenabschluss registrierte
  Gruppen werden in die Standardfreigabe einbezogen und haben dadurch bessere Chancen.
- **Umgeschlüsselte Sichten** (REP-11): Jede durch die heutige Struktur neu entstehende Gruppe einer
  alten Kampagne wird mit Algorithmus B gegen das Register **dieser alten Kampagne** geprüft.

## 5. Ergänzende Regeln (Verteidigung in der Tiefe)

| Nr. | Regel | Standard | Konfigurierbar |
|---|---|---|---|
| Z-1 | Mindestanzahl gültiger Antworten k (DS-01) | 5 | je Mandant ≥ 5 (E-18), je Frage erhöhbar |
| Z-2 | Verteilungsdarstellung (Balken je Skalenwert) erst ab `k_dist` | 10 | ja, ≥ k |
| Z-3 | Gleichgewichtung nur über einzeln freigegebene Umfragen (Satz 3) | fix | nein |
| Z-4 | Kategoriewert nur, wenn alle Fragen der Kategorie freigegeben | fix | nein |
| Z-5 | Keine Ergebnisse während Laufzeit (DS-08) | fix | nein |
| Z-6 | Zeitreihen-Δ nur zwischen zwei freigegebenen Punkten | fix | nein |
| Z-7 | Beteiligungszahlen < k werden als «< k» angezeigt (kosmetisch, s. R-08) | an | ja |
| Z-8 | Rundung der Anzeige (1 Nachkommastelle) – *nicht* Teil der Garantie | an | nein |
| Z-9 | Ablehnungsmeldungen enthalten keine n-Werte von Atomen (T-22) | fix | nein |
| Z-10 | Rate-Limit für Gruppenprüfungen je Benutzer | 20/Tag | ja |

**Änderung von k:** `k` wird je Kampagne bei Veröffentlichung eingefroren. Eine spätere Änderung gilt
nur für künftige Kampagnen – sonst könnte Herabsetzen nachträglich Ergebnisse freilegen, und
Heraufsetzen könnte bereits Bekanntes nicht mehr zurückholen.

> **Entscheid E-18 (PO, v0.2):** Harte Untergrenze k = 5, höhere Werte konfigurierbar, je Kampagne eingefroren.

> **E-19 (v0.2):** Einstimmigkeitsschutz wird im MVP berücksichtigt. Vorschlag zur Freigabe:
> **Regel H1–H6** in [Dokument 16 §3](16_Vertiefte-Offenlegungsanalyse.md) (Ausweisungsstufen,
> zwei Atomregeln, Kappung, ganzzahlige Ableitungsprüfung, einheitlicher Status, Teilnahmezahlen
> nur für freigegebene Gruppen). Z-2 und Z-7 werden durch H1/H6 ersetzt.

> **Entscheidung E-20 (Empfehlung):** Kein Differential-Privacy-Rauschen im MVP. Begründung: Bei
> Teams von 5–15 Personen zerstört kalibriertes Rauschen die Aussagekraft und ist schwer
> erklärbar. Für organisationsweite, veröffentlichte Kennzahlen in einer späteren Stufe prüfbar.

## 6. Darstellung unterdrückter Ergebnisse (DS-07)

**Geändert in v0.2 (Dok. 16 §2.4):** Es gibt nach aussen **einen einheitlichen Status** ohne Sperrgrund.

| Fall | Anzeige | Tooltip |
|---|---|---|
| Gesperrt (beliebiger Grund: n < k, sekundär, Regel H4) | `—` mit Schraffur, «nicht ausgewiesen» | «Aus Datenschutzgründen nicht ausgewiesen.» |
| Gruppe abgelehnt | einheitlicher Hinweis | «Diese Auswertung kann aus Datenschutzgründen nicht ausgewiesen werden.» |
| Kategorie unvollständig | `(—)` | «Mindestens eine Frage dieser Kategorie ist nicht ausgewiesen.» |
| Gleichgewichtung eingeschränkt | Wert mit Fussnote | «gleichgewichtet über 7 von 9 Teams» |

Exporte enthalten die Spalte `status` mit nur zwei Werten (`ausgewiesen`, `nicht_ausgewiesen`).
Der interne Grund wird ausschliesslich im Datenschutz-Protokoll geführt.

## 7. Nachweisbarkeit (DS-10)

1. **Formale Begründung:** Sätze 1–3 oben.
2. **Unabhängiger Angreifer-Simulator** (Dok. 12, TS-DS): erzeugt zufällige Strukturen, Histogramme
   und Gruppenanfragen, lässt den Offenlegungsdienst entscheiden und prüft mit einer **separaten
   Implementierung** (exakte rationale Lineare Algebra), dass für keine Teilmenge U mit
   `0 < n_U < k` der Indikatorvektor `e_U` im Zeilenraum der freigegebenen Gruppen liegt.
3. **Invariantenprüfung im Betrieb:** Nächtlicher Job prüft die Atomregel über das gesamte Register
   aller Kampagnen und alarmiert bei Verletzung (sollte nie eintreten).
4. **Öffentliche Regelbeschreibung** für Teilnehmende (UM-06), versioniert (`disclosure_policy_version`).
5. **Externe Prüfung:** Empfehlung, das Konzept vor dem produktiven Einsatz durch eine unabhängige
   Stelle (Datenschutzberatung/Statistik) reviewen zu lassen (offener Punkt O-03).
