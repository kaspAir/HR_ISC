# 05 – Mathematisch nachvollziehbares Aggregationskonzept

Bezug: REP-01…11, FB-05, FB-07, DS-07

## 1. Datengrundlage

Für jede Zelle (Umfrage `s`, Frageversion `q`) liegt ausschliesslich ein Histogramm vor:

- `c_{s,q}(v)` = Anzahl Antworten mit Skalenwert `v ∈ {min,…,max}`
- `c_{s,q}(NA)` = Anzahl «kann ich nicht beurteilen»
- `B_s` = Anzahl Abgaben (verwendete Tokens), `T_s` = ausgegebene Tokens (nicht widerrufen)

Daraus **suffiziente Statistiken** (exakte Ganzzahlen):

| Grösse | Formel |
|---|---|
| gültige Antworten | `n_{s,q} = Σ_v c_{s,q}(v)` (ohne NA, ohne fehlend – REP-08) |
| Summe | `S_{s,q} = Σ_v v · c_{s,q}(v)` |
| Quadratsumme | `Q_{s,q} = Σ_v v² · c_{s,q}(v)` |
| nicht beurteilbar | `NA_{s,q} = c_{s,q}(NA)` |
| fehlend | `M_{s,q} = B_s − n_{s,q} − NA_{s,q}` |

**Grundsatz REP-09:** Jede Aggregation erfolgt durch **Summation der Histogramme bzw. suffizienten
Statistiken**, nie aus gerundeten oder abgeleiteten Werten. Gerundet wird ausschliesslich bei der
Darstellung.

## 2. Kennzahlen für eine Auswertungsgruppe G (Menge von Umfragen derselben Kampagne)

### 2.1 Gewichtung nach gültigen Antworten (Standard, REP-06/07)

```
n_G = Σ_{s∈G} n_s          S_G = Σ_{s∈G} S_s          Q_G = Σ_{s∈G} Q_s

Mittelwert          x̄_G = S_G / n_G
Stichprobenvarianz  s²_G = (Q_G − S_G² / n_G) / (n_G − 1)
Standardabweichung  s_G  = √s²_G
Verteilung          p_G(v) = Σ_s c_s(v) / n_G
Zustimmungsanteil   Top2_G = (c_G(max−1) + c_G(max)) / n_G
```

Interpretation: Jede gültige Antwort zählt gleich. Grosse Teams prägen das Ergebnis stärker.

### 2.2 Gleichgewichtung der Teams (REP-06)

```
x̄^eq_G = (1/|G*|) · Σ_{s∈G*} (S_s / n_s)
```

mit **G\* = Menge der Umfragen in G, deren Einzelergebnis für q selbst freigegeben ist** (Dok. 07).

Interpretation: Jedes Team zählt gleich, unabhängig von seiner Grösse.

> **Wichtige Datenschutzregel (begründet in Dok. 07, Satz 3):** Gleichgewichtete Mittelwerte über
> Teams, deren Einzelergebnis gesperrt ist, würden zusammen mit dem gewichteten Mittel ein
> lösbares Gleichungssystem ergeben und gesperrte Teamwerte offenlegen. Gesperrte Teams werden
> daher aus der Gleichgewichtung ausgeschlossen; die Anzeige nennt «gleichgewichtet über 7 von 9
> Teams». Ist `|G*| < 2`, wird kein gleichgewichteter Wert ausgewiesen.

> **Offene Entscheidung E-13:** Gleichgewichtung über Teams (flach) oder verschachtelt über die
> jeweils direkten Untereinheiten (jede Abteilung zählt gleich, darin jedes Team gleich)?
> Empfehlung: flach im MVP; verschachtelt als Ausbaustufe.

### 2.3 Kategoriewerte

Für eine Kategorie K mit identischer Signatur `{q_1,…,q_m}` in allen Umfragen von G:

```
x̄_{G,K} = (1/m) · Σ_j x̄_{G,q_j}     (nach Umpolung negativer Fragen)
```

Jede Frage zählt gleich (eine Frage mit vielen «nicht beurteilbar» erhält nicht weniger Gewicht).
Ist mindestens eine Frage der Kategorie für G gesperrt, wird **kein** Kategoriewert ausgewiesen,
sondern «unvollständig» – damit bleiben Kategoriewerte zwischen Gruppen vergleichbar.

### 2.4 Beteiligung (REP-10)

```
Rücklaufquote_G = Σ_s B_s / Σ_s T_s
```

Hinweis in der Anzeige: `T_s` ist die Zahl **ausgegebener Tokens**, nicht die Teamgrösse.
Bei Rücklauf < 50 % (konfigurierbar) erscheint der Hinweis «eingeschränkte Aussagekraft».

## 3. Rundung und Rechengenauigkeit

- Berechnung mit exakter Arithmetik (Ganzzahlen bzw. `BigDecimal` mit ≥ 12 Nachkommastellen); keine Fliesskommazahlen in der Aggregationskette.
- Darstellung: Mittelwerte und Standardabweichungen 1 Nachkommastelle, Anteile ganze Prozent.
- Rundungsregel: kaufmännisch (half away from zero).
- Exporte enthalten dieselben gerundeten Werte plus `n`, Berechnungsmethode und Hinweise; **keine**
  Summen, damit Dritte nicht ausserhalb der Anwendung falsch weiteraggregieren (E-14, Empfehlung).

## 4. Rechenbeispiel (Prüfbeispiel für Tests)

Kampagne 2027-Q1, Frage `CORE.PSYSAFE.01`, Skala 1–5, k = 5.

| Team | c(1) | c(2) | c(3) | c(4) | c(5) | NA | n | S | Q | x̄ exakt |
|---|---|---|---|---|---|---|---|---|---|---|
| A | 0 | 1 | 2 | 4 | 3 | 1 | 10 | 39 | 161 | 3.900 |
| B | 1 | 1 | 2 | 1 | 1 | 0 | 6 | 18 | 64 | 3.000 |
| C | 0 | 0 | 2 | 3 | 3 | 2 | 8 | 33 | 141 | 4.125 |
| **Σ** | 1 | 2 | 6 | 8 | 7 | 3 | **24** | **90** | **366** | |

- Gewichtet: `x̄ = 90/24 = 3.75` → Anzeige **3.8**
- Varianz: `(366 − 90²/24)/23 = 28.5/23 = 1.23913…` → SD **1.1**
- Gleichgewichtet: `(3.9 + 3.0 + 4.125)/3 = 3.675` → Anzeige **3.7**
- Top-2: `(8+7)/24 = 62.5 %` → **63 %**
- NA fliessen nirgends ein (REP-08).
- **Falsch (verboten, REP-09):** aus gerundeten Teamwerten 3.9 / 3.0 / 4.1 gewichtet
  `(39 + 18 + 32.8)/24 = 3.7417` → 3.7 statt korrekt 3.8.

## 5. Zeitliche Entwicklung (REP-04, REP-11)

- Eine Zeitreihe verbindet Werte derselben Gruppe über Kampagnen, **nur** für dieselbe Frageversion
  oder dieselbe Vergleichbarkeitsfamilie (FB-05).
- Differenzen (Δ) werden nur angezeigt, wenn beide Punkte freigegeben sind.
- **Strukturtreue Sicht (Standard):** Jede Kampagne wird mit ihrem eigenen Schnappschuss
  ausgewertet. Hat sich die Zusammensetzung einer OE zwischen zwei Kampagnen geändert
  (andere Befragungseinheiten), erhält der Punkt das Merkmal «Zusammensetzung geändert» mit
  Detailangabe (z. B. «+ Team D, − Team B»).
- **Umgeschlüsselte Sicht (optional):** Vergangene Kampagnen werden auf die *heutige* Struktur
  abgebildet (über `org_unit_lineage` und aktuelle Zuordnung). Die so entstehenden Gruppen sind
  neue Auswertungsgruppen der alten Kampagne und durchlaufen die Offenlegungsprüfung (Dok. 07).
  Die Sicht ist dauerhaft als «umgeschlüsselt» gekennzeichnet (ORG-06: nichts verändert sich unbemerkt).

## 6. Vergleiche zwischen Organisationseinheiten (REP-05)

- Nur Kernfragen bzw. Kernkategorien mit identischer Signatur werden nebeneinandergestellt (FB-07).
- Vergleich nur innerhalb derselben Kampagne oder derselben Berichtsperiode.
- **Keine Ranglisten** (MA-05). Darstellung als Heatmap in Strukturreihenfolge, nicht sortiert nach Wert.
- Unterschiede unter einer Mindestdifferenz (Standard 0.3 Skalenpunkte) werden als «nicht
  bedeutsam» grau dargestellt, um Überinterpretation kleiner Stichproben zu vermeiden.

> **Offene Entscheidung E-15:** Sollen Konfidenzintervalle angezeigt werden? Empfehlung: nein im MVP
> (bei Likert-Daten und kleinen n leicht missverstanden); stattdessen n und Mindestdifferenz.
