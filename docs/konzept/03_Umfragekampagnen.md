# 03 – Organisationsweite Umfragekampagnen

Bezug: UM-01…06, FB-01/02, DS-08, MA-01…05

## 1. Konzept

Jede Umfrage gehört zu genau einer **Kampagne**. Eine Kampagne bündelt:

- eine **Berichtsperiode** (UM-03), z. B. «2027-Q1»,
- eine **Kernfragebogen-Version** (für alle Befragungseinheiten identisch, UM-02),
- einen **Geltungsbereich** aus einer oder mehreren Wurzel-OE (mit/ohne Nachkommen) bzw. einzelnen Teams (UM-01),
- Laufzeit (öffnet/schliesst), den eingefrorenen Schwellenwert `k` und die Version der Offenlegungsregeln.

Eine Ad-hoc-Umfrage für ein einzelnes Team ist eine Kampagne mit genau einer Befragungseinheit.
Dadurch gibt es **einen** Codepfad für alle Fälle.

## 2. Lebenszyklus

```
Entwurf ──(Prüfung bestanden)──> Geplant ──(opens_at)──> Laufend ──(closes_at | manuell)──> Geschlossen ──> Ausgewertet
   │                                 │                                                      │
   └── verwerfen                      └── zurückziehen (nur vor Öffnung)                     └── Archiviert
```

| Übergang | Effekt |
|---|---|
| Entwurf → Geplant (**Veröffentlichung**) | Struktur-Schnappschuss (UM-04), effektive Fragebogen je Befragungseinheit eingefroren (FB-06), `k` und Regelversion eingefroren, Plausibilitätsprüfungen (s. 4). |
| Geplant → Laufend | Tokens werden gültig. |
| Laufend | **Keine Ergebnisse, keine Rücklaufquoten, keine Schwellenindikatoren** (DS-08, E-09). Sichtbar: nur Status «läuft» und die ausgegebene Tokenzahl. |
| Laufend → Geschlossen | Tokens ungültig; keine Abgaben mehr. |
| Geschlossen → Ausgewertet | Offenlegungsdienst berechnet die **Standardfreigabe** (Dok. 07) deterministisch; danach sind Ergebnisse abrufbar. |

> **Entscheid E-09 (PO, v0.2):** Während der Laufzeit weder Zwischenergebnisse noch Teilnahmezahlen
> noch Schwellenindikatoren – auf keinem Kanal. Eine sich live ändernde Anzeige erlaubt in Kombination
> mit Beobachtung («Frau X hat eben abgegeben») Rückschlüsse auf Teilnahme und Antworten Einzelner.

## 3. Ablauf «Kampagne anlegen» (Assistent)

1. Berichtsperiode und Name wählen.
2. Kernfragebogen-Version wählen (nur veröffentlichte Versionen).
3. Geltungsbereich wählen (Baum mit Mehrfachauswahl; Vorschau der Befragungseinheiten).
4. Zusatzfragen: Übersicht, welche OE welche Zusatzfragebogen beisteuern (Dok. 04).
5. Laufzeit, Erinnerungstexte, Sprachen.
6. **Datenschutz-Vorprüfung** (siehe 4).
7. Veröffentlichen (Vier-Augen-Prinzip optional konfigurierbar).
8. Token-Pakete je Befragungseinheit erzeugen (Anzahl = gewünschte Teilnehmendenzahl).

## 4. Datenschutz-Vorprüfung bei Veröffentlichung

| Prüfung | Ergebnis |
|---|---|
| Befragungseinheiten mit Grössenband < k + Puffer (Standard: < 8) | **Warnung** mit Vorschlag, die Einheit mit einer Nachbareinheit zu einer gemeinsamen Befragungseinheit zusammenzulegen. |
| Tokenzahl einer Einheit > Grössenband-Obergrenze + 10 % | Blockierend bis Freigabe Datenschutz (Sybil-Risiko, T-07, Dok. 16 §2.6). |
| Zusatzfragen, die Personenmerkmale erfragen (Schlüsselwortprüfung: Alter, Geschlecht, Funktion …) | Blockierend, bis Datenschutzverantwortung freigibt. |
| Registrierte Auswertungsgruppen, die mit dem Geltungsbereich überlappen | Hinweis, dass sie in die Standardfreigabe einbezogen werden. |

**Zusammengelegte Befragungseinheit:** Eine Kampagne kann eine virtuelle Befragungseinheit
«Team A + Team B» bilden. Für diese Kampagne existiert dann nur das gemeinsame Ergebnis.
Dies ist die wirksamste Massnahme gegen Kleinstteams.

## 5. Token-Verteilung (UM-05)

- Erzeugung: kryptographisch zufällig, 128 Bit, Base32 mit Prüfziffer, gruppiert lesbar.
- Ausgabeformate: PDF-Bogen mit abtrennbaren Kärtchen (QR + Kurzcode), CSV für Serienmail.
- **Empfohlenes Verfahren** (Teil der Teilnahmeinformation): Kärtchen werden gemischt und
  zufällig gezogen oder per Serienmail durch eine Stelle verschickt, die keinen Ergebniszugriff
  hat. Der Erzeuger sieht die Klartext-Tokens genau einmal.
- Nachgenerierung zusätzlicher Tokens ist möglich und wird für Teilnehmende sichtbar
  («Für dieses Team wurden 9 Zugangscodes ausgegeben») – Transparenz gegen Sybil-Angriffe.
- Widerruf ungenutzter Tokens möglich; verwendete Tokens sind nicht mehr einer Abgabe zuordenbar.

## 6. Transparenz für Teilnehmende (UM-06)

Die Teilnahmeseite zeigt vor dem ersten Klick, in einfacher Sprache und in allen Mandantensprachen:

- Wer die Befragung durchführt, Zweck und Berichtsperiode.
- Dass keine Anmeldung, keine IP-Speicherung und keine Speicherung des Abgabezeitpunkts erfolgt.
- Dass nur Antwortzähler gespeichert werden; dass Ergebnisse erst nach Abschluss und nur bei
  mindestens `k` gültigen Antworten je Frage und Gruppe sichtbar sind.
- Wie viele Tokens für die eigene Befragungseinheit ausgegeben wurden.
- Wer welche Ergebnisebene sieht (Teamleitung, übergeordnete Führung, Organisation).
- Restrisiken in verständlicher Form (z. B. «In sehr kleinen Teams kann bei einstimmigen
  Antworten erkennbar sein, dass alle gleich geantwortet haben.»).
- Link auf die vollständige, öffentliche Beschreibung der Berechnungs- und Offenlegungsregeln.

Jede Frage enthält die Option «kann ich nicht beurteilen»; Fragen dürfen übersprungen werden.

## 7. Massnahmenmanagement (MA-01…05)

- Massnahmen hängen an einer **OE** (Pflicht) und optional an Kampagne und/oder Kategorie (MA-02).
- Felder: Titel, Beschreibung, Verantwortlichkeit (Freitext-Funktion oder Benutzer), Zieltermin,
  Status (offen / in Arbeit / umgesetzt / verworfen), Wirkungsnotiz (MA-04).
- Sichtbarkeit: `MEASURE_READ` mit Vererbung – übergeordnete Führung sieht Status aller
  Massnahmen darunter (MA-03).
- **MA-05 – Schutz vor Leistungscontrolling:** Keine Rankings von Teams oder Führungspersonen,
  keine Ampel «Führungsperson X», keine Auswertung «Massnahmen je Person». Kennzahlen zu
  Massnahmen werden nur je OE und nur als Status-Übersicht gezeigt. Die Nutzungsbedingungen
  (Anzeige beim ersten Login, zu bestätigen) halten den Zweck fest.

## 8. Mitarbeitenden-Freigabe (E-10, MVP)

> **Entscheid E-10 (PO, v0.2):** Freigabe ausgewählter aggregierter Ergebnisse und Massnahmen an
> Mitarbeitende bereits im MVP.

- Wer `RESULT_PUBLISH` besitzt, stellt aus **bereits freigegebenen** Aggregaten und Massnahmen seines
  Bereichs eine «Mitarbeitenden-Ansicht» zusammen.
- Zugang ohne Benutzerkonto über einen nicht erratbaren Link (128 Bit, widerrufbar, ablaufend);
  der Link-Schlüssel steht im URL-Fragment (nicht in Server-Logs).
- Die Ansicht ist ein eigener Auswertungskanal und läuft durch denselben Offenlegungsdienst
  (Register-Einträge, einheitlicher Status, gleiche Genauigkeit). Sie kann nie mehr zeigen als
  die Führungsansicht.
- Massnahmen werden ohne Namen von Verantwortlichen gezeigt, sofern nicht ausdrücklich gewählt.
- Jede Veröffentlichung und jeder Widerruf wird protokolliert; die Zugriffe der Mitarbeitenden nicht.
