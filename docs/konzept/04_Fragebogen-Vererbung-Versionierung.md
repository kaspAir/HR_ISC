# 04 – Fragebogenvererbung und Versionierung

Bezug: FB-01…07, REP-05, UM-02

## 1. Ebenen

| Ebene | Wer pflegt | Bindung |
|---|---|---|
| **Kernfragebogen** | Fragebogenverantwortung Kern (Wurzel-OE) | Für alle Befragungseinheiten einer Kampagne identisch. Unveränderbar durch untergeordnete OE (FB-03). |
| **Zusatzfragebogen einer OE** | Führung/Kampagnenverantwortung der OE | Wird an Befragungseinheiten **unterhalb** dieser OE angehängt. Pro Frage wählbar: *verbindlich für Untereinheiten* oder *nur für diese Ebene/vorschlagsweise*. |
| **Teamzusatz** | Teamleitung | Nur für das eigene Team. |

## 2. Effektiver Fragebogen einer Befragungseinheit

Bei Veröffentlichung der Kampagne wird für jede Befragungseinheit `u` mit Pfad
`Wurzel = o_0, o_1, …, o_m = u` (aus dem Schnappschuss) berechnet:

```
effektiv(u) = Kern(Kampagne)
            ⊕ Zusatz(o_1, verbindlich) ⊕ … ⊕ Zusatz(o_{m-1}, verbindlich)
            ⊕ Zusatz(u)
```

- Reihenfolge: Kern zuerst, dann von oben nach unten. Doppelte Frageversionen werden entfernt
  (erste Position gilt).
- Kernfragen können **nicht** entfernt, umformuliert oder umsortiert werden (FB-03) – das API
  bietet dafür schlicht keine Operation.
- Längenbegrenzung (konfigurierbar, Standard 25 Fragen), damit Zusatzfragen den Puls nicht
  verwässern. Überschreitung blockiert die Veröffentlichung.
- Ergebnis wird als `survey_item` eingefroren und mit `effective_questionnaire_hash` versehen.

## 3. Identität und Versionen (FB-04…06)

- `question.id` ist ein stabiler Identifikator (UUID + lesbarer Schlüssel, z. B. `CORE.PSYSAFE.01`).
- Jede inhaltliche Änderung erzeugt eine neue `question_version` (Text, Skala, Kategorie, Polarität).
- **Veröffentlichte Versionen sind unveränderlich** (FB-06): DB-Trigger verweigert UPDATE auf
  veröffentlichten Frage- und Fragebogenversionen; der Inhalt wird zusätzlich gehasht.
- Übersetzungen sind Teil der Version. Korrektur eines Tippfehlers = neue Version.

### Vergleichbarkeit (FB-05)

**Grundregel:** Zwei Antworten sind nur vergleichbar, wenn sie zur **gleichen `question_version`** gehören.

Ausnahme nur durch ausdrückliche, protokollierte **Vergleichbarkeitserklärung**:
Die Fragebogenverantwortung Kern kann Versionen derselben Frage einer `comparability_family`
zuordnen (z. B. reiner Tippfehler, sprachliche Glättung einer Übersetzung). Die Erklärung
enthält Begründung, Datum und Person und wird in jeder Zeitreihe als Fussnote angezeigt.
Skalenänderungen und Polaritätswechsel sind **nie** erklärbar vergleichbar (systemseitig blockiert).

> **Entscheid E-11 (PO, v0.2):** Vergleichbarkeit geänderter Frageversionen nur aufgrund eines
> ausdrücklichen fachlichen Entscheids unter Anwendung des Vier-Augen-Prinzips (erfassende und
> bestätigende Person verschieden, beide protokolliert).

## 4. Kategorien

- Kategorien (z. B. «Psychologische Sicherheit», «Arbeitsbelastung») gruppieren Fragen.
- Ein **Kategoriewert** wird nur zwischen Gruppen verglichen, wenn die **Kategorie-Signatur**
  (sortierte Menge der Frageversionen der Kategorie im jeweiligen Fragebogen) identisch ist.
  Sonst Anzeige «nicht vergleichbar – unterschiedliche Fragen».
- Kernkategorien enthalten ausschliesslich Kernfragen. Zusatzfragen erhalten eigene, als
  «spezifisch» gekennzeichnete Kategorien.

## 5. Unterscheidung in der Auswertung (FB-07)

Jede Frage trägt in jeder Ansicht ein Herkunftsmerkmal:

| Merkmal | Bedeutung | Vergleich mit anderen OE |
|---|---|---|
| **Kern** | Organisationsweit identisch | ja |
| **Zusatz (OE X)** | Aus Zusatzfragebogen von OE X | nur innerhalb der Einheiten, die ihn erhalten haben |
| **Team** | Teamzusatz | nein |

## 6. Skalen

> **Entscheid E-12 (PO, v0.2):** 5-stufige Zustimmungsskala (1 = trifft gar nicht zu … 5 = trifft
> voll zu), ergänzt um «Nicht beurteilbar»; jede Frage darf unbeantwortet bleiben.
> Negativ formulierte Fragen werden mit `polarity = negativ` gekennzeichnet und in Kategoriewerten
> umgepolt (`x' = min + max − x`). Die Skala ist pro Frageversion fixiert.

## 7. Umsetzung (Inkrement 2.1)

Umgesetzt gemäss [ADR-0010](../adr/0010-fragebogenmodell-und-versionierung.md). Präzisierungen gegenüber diesem Konzept:

- Ein Zusatzfragebogen enthält nur Fragen der eigenen Einheit; vererbte Fragen kommen ausschliesslich über die
  Verbindlichkeit der übergeordneten Zusatzfragebogen hinzu.
- Positionen verweisen auf konkrete Frageversionen; neue Frageversionen werden erst mit einer neuen Fragebogenversion übernommen.
- Die Vergleichbarkeitserklärung (E-11) gilt für Kern- und Zusatzfragen; berechtigt ist, wer die Frage bearbeiten darf.
- Die Längenbegrenzung (25 Fragen) ist in 2.1 ein Hinweis in der Vorschau; blockierend wird sie bei der Kampagnenveröffentlichung (2.2).
