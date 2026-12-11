# 08 – Benutzeroberflächen

Bezug: REP-01…12, FB-07, DS-07/08, MA-03, UM-06

Grundsätze: WCAG 2.1 AA, Sprachen DE/FR/IT/EN, keine Ranglisten (MA-05), jede Zahl mit n und
Methode erreichbar (REP-10), gesperrte Werte klar unterscheidbar von «0» oder «keine Daten».
Die Ebenenbezeichnungen («Value Stream», «Abteilung») stammen aus der Konfiguration der OE-Typen.
Ein und dieselbe **Auswertungsansicht** dient allen Ebenen; sie passt sich an den Typ der Gruppe an.

## 1. Teamauswertung (REP-01)

```
┌ TeamPulse ─ Team Atlas (Value Stream Zahlungsverkehr › Abteilung Plattform) ─────────────┐
│ Kampagne [2027-Q1 ▼]  Vergleich mit [2026-Q4 ▼]  Methode: gewichtet nach Antworten (i)  │
│ Rücklauf 9/12 Tokens (75 %)   Kernfragebogen v3   Struktur: Stand 2027-02-01            │
├───────────────────────────────────────────────────────────────────────────────────────────┤
│ KERNKATEGORIEN                         Wert   Δ Vorperiode   Verlauf (4 Perioden)         │
│ Psychologische Sicherheit              4.1    +0.3           ▁▃▅▆                        │
│ Arbeitsbelastung                       2.9    −0.1 (n.b.)    ▅▅▄▄                        │
│ Zusammenarbeit                         (—)    –              unvollständig (i)           │
├───────────────────────────────────────────────────────────────────────────────────────────┤
│ FRAGEN                     Herkunft  Wert  n   Verteilung (ab n≥10)                      │
│ Ich kann Fehler ansprechen  Kern      4.3   9   [ausgeblendet, n<10] (i)                 │
│ Prioritäten sind klar       Kern      3.4   8                                            │
│ Release-Prozess hilft uns   Zusatz VS 3.0   7                                            │
│ Unsere Retros wirken        Team       —    –   nicht ausgewiesen (i)                    │
├───────────────────────────────────────────────────────────────────────────────────────────┤
│ MASSNAHMEN (3 offen, 1 umgesetzt)                               [+ Massnahme erfassen]   │
└───────────────────────────────────────────────────────────────────────────────────────────┘
```
«n.b.» = Differenz unter Mindestdifferenz (nicht bedeutsam), grau.

## 2. Value-Stream- bzw. Bereichsauswertung (REP-02, REP-05)

```
┌ Value Stream Zahlungsverkehr ─ 2027-Q1 ─ 6 Teams, 48 gültige Antworten, Rücklauf 71 % ────┐
│ Ansicht: (•) gewichtet nach Antworten  ( ) Teams gleich gewichtet (über 5 von 6 Teams)    │
├───────────────────────────────────────────────────────────────────────────────────────────┤
│ GESAMT                    Psych. Sicherheit 3.9 │ Belastung 3.1 │ Zusammenarbeit 3.7         │
├───────────────────────────────────────────────────────────────────────────────────────────┤
│ HEATMAP Kernkategorien (Strukturreihenfolge, keine Sortierung nach Wert)                   │
│                     Psych.Sich.  Belastung  Zusammenarb.  Rücklauf                         │
│  Team Atlas           4.1          2.9         (—)         75 %                            │
│  Team Boreas          3.8          3.3         3.6         80 %                            │
│  Team Cirrus          ▨▨▨          ▨▨▨         ▨▨▨         < 5     ← nicht ausgewiesen     │
│  Team Delta           ▨▨▨          ▨▨▨         ▨▨▨         70 %    ← zum Schutz (i)        │
│  Team Eos             3.7          3.0         3.9         65 %                            │
│  Team Fjord           4.0          3.2         3.8         72 %                            │
├───────────────────────────────────────────────────────────────────────────────────────────┤
│ Zeitverlauf Gesamt  ▁▂▄▅  (Zusammensetzung 2026-Q3 geändert: + Team Fjord) (i)            │
│ [Export ▼ CSV | XLSX | PDF]   [Massnahmen im Bereich: 11 offen, 4 überfällig, 7 umgesetzt]│
└───────────────────────────────────────────────────────────────────────────────────────────┘
```

## 3. Organisationsweite Auswertung (REP-02, REP-04, REP-05)

```
┌ Organisation ─ Kampagne 2027-Q1 ─ 214 Teams, 1 783 gültige Antworten ───────────────────┐
│ Baum                           │ Kernkategorien                                           │
│ ▾ Organisation         3.8 ●   │   Psych. Sicherheit  3.8  ▃▄▅▅  (4 Perioden)             │
│   ▸ Bereich Betrieb    3.7     │   Belastung          3.0  ▅▄▄▃                           │
│   ▾ Bereich Entwicklung 3.9    │   Zusammenarbeit     3.8  ▄▄▅▅                           │
│      ▸ VS Zahlungsverkehr 3.9  │                                                          │
│      ▸ VS Register     3.8     │ Vergleich direkte Untereinheiten (Heatmap wie oben)       │
│   ▸ Stab               ▨▨▨     │                                                          │
├────────────────────────────────┴──────────────────────────────────────────────────────────┤
│ Sicht: (•) strukturtreu (Stand je Kampagne)  ( ) auf heutige Struktur umgeschlüsselt (i)  │
│ Massnahmen-Übersicht je Ebene: offen / in Arbeit / umgesetzt / überfällig                  │
└───────────────────────────────────────────────────────────────────────────────────────────┘
```

## 4. Freie Auswertungsgruppen (ORG-07, REP-03)

1. «Neue Auswertungsgruppe» → Teams aus dem eigenen Berechtigungsbereich wählen (Baum mit Checkboxen).
2. Zweck angeben → Antrag an Datenschutzverantwortung.
3. Nach Genehmigung: Prüfung je Kampagne/Frage durch Algorithmus B; Ergebnisanzeige wie §2 mit
   Kennzeichnung «freie Gruppe» und Liste der Kampagnen, für die sie abgelehnt wurde.

## 5. Teilnahme (UM-06, IAM-08)

```
┌ Pulsbefragung 2027-Q1 – Team Atlas ─────────────────────────────── DE | FR | IT | EN ┐
│ ✔ Anonym: keine Anmeldung, keine IP, kein Zeitpunkt gespeichert.  [So funktioniert's]│
│ ✔ Ergebnisse erst nach Abschluss, nur bei mindestens 5 Antworten je Frage.          │
│ ✔ Für Ihr Team wurden 12 Zugangscodes ausgegeben.                                    │
│ ⚠ Restrisiken in einfacher Sprache [anzeigen]                                        │
│                                                       [Befragung starten]           │
└──────────────────────────────────────────────────────────────────────────────────────┘
 Frage 3 von 14 ▓▓▓░░░░░░░
 «Ich kann in meinem Team Fehler offen ansprechen.»
 ( ) 1 trifft gar nicht zu  ( ) 2  ( ) 3  ( ) 4  ( ) 5 trifft voll zu  ( ) kann ich nicht beurteilen
 [Zurück] [Überspringen] [Weiter]          Antworten bleiben bis zum Absenden nur in Ihrem Browser.
```

## 6. Administration

| Ansicht | Inhalt |
|---|---|
| Struktur | Baum mit Drag & Drop (Verschieben mit Stichtag und Grund), Versionen-Zeitleiste je OE, Archivieren, Lineage erfassen |
| OE-Typen | Bezeichnungen je Sprache, «darf Befragungseinheit sein» |
| Benutzer & Rollen | Zuweisungen mit Scope/Vererbung/Gültigkeit, SoD-Warnungen, Vier-Augen-Bestätigung |
| Fragebogen | Kernfragebogen-Editor, Zusatzfragebogen je OE, Versionen-Diff, Vergleichbarkeitserklärungen |
| Kampagnen | Assistent (Dok. 03), Statusübersicht, Token-Pakete |
| Datenschutz | Gruppenanträge, Schwellenwerte, Register-Einsicht (nur Metadaten), Invariantenbericht |
| Audit | Filterbares Protokoll, Kettenprüfung |
