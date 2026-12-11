# ADR-0010: Fragebogenmodell, Versionierung, Vererbung und Vergleichbarkeit (Inkrement 2.1)

- **Status:** angenommen
- **Datum:** 2026-12-11
- **Bezug:** Dok. 04; FB-01 bis FB-07, E-11, E-12; Freigabe Inkrement 2.1

## Entscheid

### 1. Identität und Versionen
- `question` trägt nur die stabile Identität: Schlüssel (z. B. `KERN.ZUS.01`), besitzende OE (NULL = Kern) und Status (aktiv/archiviert).
- Jeder Inhalt liegt in `question_version`:
  - Texte und Hilfetexte DE/FR/IT/EN
  - Kategorie, Skala, «Nicht beurteilbar» ja/nein, Polarität
- Je Frage gibt es höchstens einen Entwurf (partieller Unique-Index).
- Beim Veröffentlichen werden eine Prüfsumme (SHA-256 über kanonisches JSON) und Zeitpunkt/Person gesetzt.
- Jede inhaltliche Änderung erfolgt über eine **neue Version** (FB-04). Historische Versionen bleiben unverändert lesbar.
- Fragebogen werden analog versioniert (`questionnaire_version` mit `questionnaire_item`).
- Positionen verweisen auf **konkrete Frageversionen**. Ein Fragebogen übernimmt eine neue Frageversion erst mit einer neuen Fragebogenversion; die Oberfläche bietet dafür «Auf neueste Version».

### 2. Unveränderlichkeit (FB-06)
Drei Schutzebenen:
1. **Dienst:** Bearbeitet werden nur Entwürfe.
2. **SQL:** Updates tragen die Bedingung `status = 'DRAFT'`.
3. **DB-Trigger:**
   - Sie verweigern `UPDATE`/`DELETE` auf veröffentlichten Frage- und Fragebogenversionen.
   - Sie verweigern jede Änderung an Positionen veröffentlichter Fragebogenversionen.
   - Das gilt auch für direkte SQL-Zugriffe der Laufzeitrolle `tp_app`.

### 3. Skala (E-12)
- Im MVP gibt es eine einzige Skala `AGREEMENT_1_5`; je Frageversion ist «Nicht beurteilbar» wählbar.
- «Unbeantwortet» ist immer zulässig und wird nicht modelliert, sondern erst bei der Abgabe (Inkrement 2.3) als fehlend gezählt.
- Das Feld `scale` erlaubt weitere Skalen ohne Schemaänderung der Fragen.

### 4. Vererbung (FB-01 bis FB-03)
`effektiv(u) = Kern ⊕ verbindliche Zusatzfragen der Vorfahren (oben → unten) ⊕ alle Zusatzfragen von u`

- Umgesetzt als reine Funktion `EffectiveQuestionnaire.compose`, durch Unit-Test über vier Ebenen geprüft.
- Kernfragen stehen immer zuerst und unverändert. Ein Zusatzfragebogen darf ausschliesslich Fragen der eigenen Einheit enthalten; Kernfragen werden mit `QUESTION_SCOPE` abgewiesen. Untereinheiten können Kernfragen also **weder ändern noch entfernen noch überschreiben**.
- «Für Untereinheiten verbindlich» je Position. Nicht verbindliche Zusatzfragen gelten nur für die Einheit selbst.
- Reihenfolge: Kategorie-Reihenfolge, danach Position im Fragebogen (beides konfigurierbar).
- Kategorien:
  - Kernfragen nur in Kernkategorien.
  - Zusatzfragen nur in Kategorien der eigenen oder einer übergeordneten Einheit.
- Vorschau je OE und Stichtag; optional mit eigenen Entwürfen. Die Herkunft wird je Frage ausgewiesen: Kern, vererbt von X oder eigene Zusatzfrage (FB-07). Der Name der Herkunftseinheit wird auch ausgegeben, wenn die Person diese Einheit sonst nicht lesen darf, denn die vererbte Frage ist ohnehin Teil ihres Fragebogens.

### 5. Vergleichbarkeit (E-11, FB-05)
- Ohne Erklärung gilt keine Vergleichbarkeit.
- Erklärung zwischen zwei **veröffentlichten** Versionen derselben Frage: Begründung ist Pflicht, Status `REQUESTED` → `APPROVED`/`REJECTED`.
- **Vier-Augen-Prinzip:**
  - im Dienst (`FOUR_EYES`, 409)
  - per DB-Check `decided_by <> requested_by`
  - entschiedene Erklärungen sind per Trigger unveränderlich
- Skalen-, Polaritäts- und «Nicht beurteilbar»-Wechsel sind nie erklärbar.
- Vergleichbarkeitsfamilien entstehen als transitive Hülle genehmigter Erklärungen.

### 6. Berechtigungen
| Aktion | Recht |
|---|---|
| Kern bearbeiten (Kategorien, Fragen, Kernfragebogen, Vergleichbarkeit von Kernfragen) | `QNR_EDIT_CORE` **mandantenweit** |
| Zusatz der OE X bearbeiten | `QNR_EDIT_SUPPLEMENT` auf X (gemäss Zuweisung inkl. Vererbung) |
| Kern lesen | Kernbearbeitung, oder Zusatzbearbeitung bzw. Kampagnenverwaltung irgendwo |
| Zusatz/Vorschau von X lesen | Zusatzbearbeitung oder Kampagnenverwaltung auf X, oder Kernbearbeitung |

- Unbekannte Objekte ergeben für eingeschränkte Personen 403 statt 404.
- `/api/qnr/scope` verweigert Konten ohne jedes Fragebogen- oder Kampagnenrecht. Diese Lücke hat der automatische Abdeckungstest gefunden; sie ist behoben.
- Fragebogenänderungen beeinflussen keine IAM- oder SoD-Invarianten und nehmen deshalb **keine** Invarianten-Sperre (ADR-0009). Parallele Versionswechsel einer Frage bzw. eines Fragebogens werden mit `SELECT … FOR UPDATE` auf der Frage bzw. dem Fragebogen serialisiert.

### 7. Inhalte als Daten
- Fragen und Fragebogen stehen nicht im Programmcode. Synthetische Beispielfragen liegen im Testdatensatz (`testdaten/…json`, Abschnitt `questionnaire`) und sind als «(Beispielfrage)» gekennzeichnet (O-06).
- Der Kernfragenkatalog des PO wird später als Daten importiert; ein Import-Werkzeug ist noch offen.

## Konsequenzen
- Kampagnen (Inkrement 2.2) frieren die effektiven Fragebogen über die Versions-IDs ein. Dank Unveränderlichkeit genügt eine Referenz; Kopien sind nicht nötig.
- Die Länge des effektiven Fragebogens wird in der Vorschau ab 25 Fragen als Hinweis gemeldet; blockierend erst bei der Kampagnenveröffentlichung.
