# 00 – Übersicht und Lesehilfe

**Produkt:** TeamPulse
**Dokumentstatus:** v0.2 – v0.1 durch den PO mit Anpassungen freigegeben (Review v0.1); v0.2 setzt die Anpassungen um
**Datum:** 2026-12-11
**Freigabeumfang:** Entwicklung und Test **ausschliesslich mit synthetischen Daten**. Keine Freigabe
für produktive Mitarbeiterbefragungen (Voraussetzungen: O-02 rechtliche Prüfungen, O-03 unabhängiges Review).
**Implementierungsstatus:** Inkrement 1 (Technische Basis und Organisationsmanagement) – siehe
[Dokument 17](17_Inkrementplanung.md)

### Änderungen v0.1 → v0.2 (Review PO)

| Bereich | Änderung | Dokument |
|---|---|---|
| Garantie P4 | Auf lineare Ableitbarkeit unter Angreifermodell L beschränkt | 07 §2, 16 §1 |
| Entscheide E-01…E-25 | gemäss PO-Entscheid übernommen | 14 |
| Neue Entscheidungen | E-26 (Schutz gegen DB/WAL/Backup-Zugriff), E-27 (Register nach Restore) | 14, 16 |
| Einstimmigkeit, Ganzzahl-Inferenz, Kennzahl-Kombination, Sperrstatus, Teilnahmedifferenz, Sybil, technische Zugriffe, Historie, Exporte | vertieft untersucht, Regel H vorgeschlagen | 16 |
| MVP | freie und gespeicherte Auswertungsgruppen, Value Streams, Mitarbeitenden-Freigabe, Historie auf allen Ebenen im MVP | 09, 10 |
| Laufende Umfragen | weder Ergebnisse noch Rücklauf noch Schwellenindikatoren | 03 |
| Simulator | ganzzahlige Prüfung (CP-SAT) und vollständige Enumeration ergänzt | 12, 16 §5 |

## 1. Ausgangslage

TeamPulse ist eine Anwendung für anonyme, wiederkehrende Kurzbefragungen von Teams (Pulsbefragungen).
Teilnehmende antworten ohne Benutzerkonto über Einmal-Tokens. Führungspersonen sehen ausschliesslich
aggregierte Ergebnisse und leiten daraus Verbesserungsmassnahmen ab.

Die erweiterten Anforderungen verschieben den Zweck von «Instrument einer Teamleitung» zu
«skalierbares Organisationsentwicklungsinstrument für grosse Organisationen» (z. B. ISC-EJPD),
ohne dass später eine Neuentwicklung nötig wird.

> **Annahme A-01:** Eine «bisherige Konzeption» lag im Projektordner `C:\Projekte\HR_ISC` und im
> GitHub-Repository nicht vor. Dieses Konzept wurde deshalb vollständig neu erstellt und deckt die
> implizite Grundfunktionalität (anonyme Befragung per Einmal-Token, Teamauswertung) mit ab.
> Falls eine frühere Konzeption existiert, ist sie nachzuliefern; Abweichungen werden dann
> abgeglichen.

## 2. Leitprinzipien

| Nr. | Prinzip | Wirkung im Konzept |
|---|---|---|
| P1 | **Anonymität by Design statt by Policy** | Es werden keine Einzelantworten gespeichert, nur Antwortzähler (Histogramme) je Befragungseinheit und Frage. Individuelle Antwortprofile sind technisch nicht vorhanden (DS-09). |
| P2 | **Ein einziges Tor für Ergebnisse** | Sämtliche Ergebnisse (UI, Export, API) laufen durch einen zentralen serverseitigen *Offenlegungsdienst*, der die Freigaberegeln erzwingt (DS-06, REP-12). |
| P3 | **Globales Freigaberegister** | Ob ein Aggregat offengelegt werden darf, hängt nicht davon ab, wer fragt, sondern davon, was *irgendwem* bereits offengelegt wurde. Damit sind auch zusammengelegte Exporte verschiedener Personen abgedeckt (DS-03…05). |
| P4 | **Nachweisbare, eng gefasste Garantie** | Die Atomregel garantiert nachweisbar nur, dass gesperrte Teilmengen nicht als **Linearkombination** freigegebener Werte bestimmbar sind (Angreifermodell L, Dok. 16 §1). Sie ist kein umfassender Anonymitätsnachweis. Ganzzahlige Inferenz, Kennzahl-Kombinationen und Einstimmigkeit werden durch Regel H und zusätzliche Prüfverfahren behandelt; Restrisiken sind ausgewiesen (DS-10). |
| P5 | **Organisationsneutralität** | Ebenentypen, Bezeichnungen, Rollen-Zuschnitte, Skalen und Schwellenwerte sind Konfiguration, nicht Code (ARC-01). |
| P6 | **Historie ist unveränderlich** | Veröffentlichte Fragebogen, Geltungsbereiche und Strukturen werden versioniert und eingefroren (FB-06, UM-04, ORG-06). |
| P7 | **Entwicklung statt Kontrolle** | Keine Funktionen, die Personen bewerten; Massnahmen beziehen sich auf Organisationseinheiten (MA-05). |

## 3. Begriffe

| Begriff | Bedeutung |
|---|---|
| Organisationseinheit (OE) | Knoten der Organisationsstruktur beliebigen Typs (Organisation, Bereich, Abteilung, Value Stream, Team …). |
| OE-Typ | Konfigurierbarer Typ mit Bezeichnung je Sprache (z. B. «Value Stream»). Keine fachliche Bedeutung im Code. |
| Befragungseinheit | OE, für die in einer Kampagne Tokens ausgegeben werden (meist ein Team). Kleinste Ebene, auf der Antworten gezählt werden. |
| Kampagne | Gemeinsamer Rahmen einer Befragungswelle: Berichtsperiode, Kernfragebogen, Geltungsbereich, Laufzeit. Jede Umfrage gehört genau einer Kampagne an (ggf. einer Kampagne mit nur einer Befragungseinheit). |
| Umfrage | Konkrete Befragung einer Befragungseinheit innerhalb einer Kampagne mit effektivem Fragebogen und Token-Pool. |
| Zelle | Kombination (Umfrage, Frageversion). Enthält das Antwort-Histogramm. |
| Auswertungsgruppe | Menge von Befragungseinheiten, über die aggregiert wird (hierarchisch abgeleitet oder frei zusammengestellt). |
| Freigaberegister | Append-only-Verzeichnis aller je offengelegten Auswertungsgruppen je Kampagne und Frageversion. |
| Atom | Maximale Menge von Befragungseinheiten, die in genau denselben freigegebenen Gruppen liegen. Kleinste Einheit, über die ein Angreifer etwas erschliessen kann. |
| k | Mindestanzahl gültiger Antworten (DS-01, Standard 5). |

## 4. Dokumentlandkarte

Siehe [README](../../README.md). Querverweise auf Anforderungen erfolgen mit deren IDs (z. B. `DS-04`).
Entscheidungen sind mit `E-xx`, Annahmen mit `A-xx`, Restrisiken mit `R-xx` gekennzeichnet und in
[Dokument 14](14_Register-Entscheidungen-Annahmen-Risiken.md) konsolidiert.

## 5. Offen zur Entscheidung durch den PO (v0.2)

1. **E-19 Regel H** (Einstimmigkeitsschutz, Dok. 16 §3) – Vorschlag zur Freigabe.
2. **E-26** Schutz gegen privilegierten technischen Zugriff – Empfehlung Variante B (verschlüsselter Eingangspuffer); berührt E-01 formal.
3. **E-27** Externes Freigabe-Journal und Sperrmodus nach Restore.
4. Ablage der externen Verankerung (E-08) – weiterhin offen.
