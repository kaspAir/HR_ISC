# 01 – Generisches Organisations- und Datenmodell

Bezug: ORG-01…08, ARC-01/02, UM-04/05, FB-04/06, DS-09, REP-11

## 1. Grundidee

Die Organisation wird als **zeitabhängiger Wald** modelliert: Jede OE hat eine stabile Identität,
ihre Eigenschaften (Name, Typ, übergeordnete OE, Status) liegen in **gültigkeitsbezogenen Versionen**.
Damit sind beliebig tiefe Hierarchien (ORG-04), Verschiebungen (ORG-05) und Historisierung (ORG-06)
ohne Sonderfälle möglich.

Für jede Kampagne wird bei Veröffentlichung ein **Struktur-Schnappschuss** des Geltungsbereichs
eingefroren (UM-04). Alle Auswertungen dieser Kampagne beziehen sich standardmässig auf diesen
Schnappschuss – eine spätere Reorganisation verändert historische Ergebnisse daher nie unbemerkt.

## 2. Entitäten (logisches Modell)

Alle fachlichen Tabellen tragen eine `tenant_id` (ARC-02). Im MVP existiert genau ein Mandant.

### 2.1 Organisation

| Entität | Wichtige Attribute | Bemerkung |
|---|---|---|
| `tenant` | id, name, settings (JSON, validiert) | MVP: genau ein Datensatz. |
| `org_unit_type` | id, key, labels{de,fr,it,en}, may_be_survey_unit (bool), sort | Konfigurierbar, z. B. «Team», «Value Stream». Keine Logik hängt am Namen. |
| `org_unit` | id (UUID), tenant_id, created_at | Nur Identität. Unveränderlich. |
| `org_unit_version` | org_unit_id, valid_from, valid_to (exkl., NULL = offen), parent_id, type_id, name{…}, external_ref, status (aktiv/archiviert), change_reason, changed_by | Keine Überlappung je org_unit (DB-Exclusion-Constraint). Parent muss im gleichen Zeitraum gültig sein; Zyklen werden serverseitig verhindert. |
| `org_unit_lineage` | predecessor_id, successor_id, kind (rename/split/merge/transfer), effective_date, comment | Dokumentiert Herkunft bei Reorganisationen; Grundlage für Zeitreihen über Strukturbrüche (REP-11). |
| `org_unit_size_hint` | org_unit_id, valid_from, headcount_band | Optional: ungefähre Teamgrösse **als Band** (z. B. «5–9»), nur für Planungswarnungen. Keine Personendaten (ORG-08). |

**Archivieren statt Löschen (ORG-05):** Eine OE wird archiviert, indem eine neue Version mit
`status=archiviert` beginnt. Archivierte OE können keine neuen Umfragen erhalten, ihre Historie bleibt.

**Verschieben (ORG-05):** Neue Version mit neuem `parent_id` ab Stichtag. Laufende Kampagnen sind
nicht betroffen (Schnappschuss).

### 2.2 Struktur-Schnappschuss je Kampagne (UM-04, ORG-06)

| Entität | Attribute |
|---|---|
| `campaign_scope_node` | campaign_id, org_unit_id, parent_org_unit_id (zum Zeitpunkt), type_id, name (Kopie), depth, path (materialisiert), is_survey_unit |

Der Schnappschuss ist nach Veröffentlichung unveränderlich (DB-Trigger verweigert UPDATE/DELETE).

### 2.3 Fragebogen (Details in Dokument 04)

| Entität | Attribute |
|---|---|
| `question` | id (stabil), tenant_id, owner_org_unit_id, is_core, created_at |
| `question_version` | id, question_id, version_no, text{…}, help{…}, scale_id, category_id, status (Entwurf/veröffentlicht/zurückgezogen), comparability_family_id (optional, s. Dok. 04) |
| `scale` | id, kind (likert), min, max, labels{…}, has_not_applicable |
| `category` | id, key, labels{…}, owner_org_unit_id, is_core |
| `questionnaire` | id, owner_org_unit_id, kind (core/supplement), name |
| `questionnaire_version` | id, questionnaire_id, version_no, status, published_at, content_hash |
| `questionnaire_item` | questionnaire_version_id, question_version_id, position, binding_for_descendants (bool) |

### 2.4 Kampagnen, Umfragen, Tokens

| Entität | Attribute |
|---|---|
| `reporting_period` | id, label, start_date, end_date |
| `campaign` | id, name, reporting_period_id, core_questionnaire_version_id, opens_at, closes_at, status, k_min (eingefroren), disclosure_policy_version (eingefroren) |
| `campaign_scope_root` | campaign_id, org_unit_id, include_descendants |
| `survey` | id, campaign_id, survey_unit_org_unit_id, effective_questionnaire_hash, status, tokens_issued, submissions |
| `survey_item` | survey_id, question_version_id, position, origin (core/OE-Zusatz/Team-Zusatz), origin_org_unit_id |
| `survey_token` | token_hash (PK), survey_id, state (offen/verwendet/widerrufen) |

**UM-05 – Token ohne Personenbezug:** Ein Token kennt nur seine Umfrage (und damit Team und Kampagne).
Gespeichert wird ausschliesslich ein Hash (Argon2id/HMAC mit Server-Pepper). Es gibt **keinen**
Zeitstempel der Verwendung, keine IP, keinen User-Agent. Der Klartext-Token existiert nur im
Verteilungsdokument (PDF/Druckbogen bzw. Link) und wird serverseitig nach Erzeugung verworfen.

### 2.5 Antworten (DS-09: keine Antwortprofile)

| Entität | Attribute |
|---|---|
| `answer_counter` | survey_id, question_version_id, value (Skalenwert oder `NA`), count |

Eine Abgabe erhöht in **einer** Transaktion die Zähler aller beantworteten Fragen und setzt den
Token auf «verwendet». Es entsteht kein Datensatz, der die Antworten einer Person verknüpft.
Unbeantwortete Fragen werden nicht gezählt; «fehlend» = `submissions − Σ count(value inkl. NA)`.

> **Entscheidung E-01 (Empfehlung):** Keine Einzelantwort-Speicherung, nur Zähler.
> *Konsequenz:* Kreuzauswertungen (z. B. Korrelation Frage 3 × Frage 7) sind unmöglich.
> *Alternative:* Speicherung entkoppelter Einzelantworten ohne Respondent-Schlüssel – bringt keinen
> analytischen Mehrwert, nur Risiko. Abgelehnt.

> **Entscheidung E-02 (Empfehlung):** Keine Freitextantworten im MVP (hohes Reidentifikationsrisiko
> über Schreibstil und Inhalte). Spätere Ausbaustufe nur mit Moderations- und Schwellenkonzept.

> **Entscheidung E-03 (Empfehlung):** Keine demografischen Merkmale (Alter, Dienstalter, Funktion).
> Sie erzeugen Kleinstzellen und sind mit P1 nicht vereinbar.

### 2.6 Offenlegung, Berechtigungen, Massnahmen, Audit

| Entität | Attribute | Dokument |
|---|---|---|
| `disclosure_release` | id, campaign_id, question_version_id, group_kind (hierarchisch/registriert/umgeschlüsselt), member_set_hash, created_at, reason | 07 |
| `disclosure_release_member` | release_id, survey_id | 07 |
| `analysis_group` | id, name, owner_user_id, status (beantragt/genehmigt/abgelehnt), approved_by | 07 |
| `analysis_group_member` | group_id, org_unit_id | 07 |
| `user_account` | id, subject (OIDC `sub`), issuer, display_name, email, status | 02 |
| `role` / `role_permission` | Rollen und Rechte (Katalog in Code, Zuschnitt konfigurierbar) | 02 |
| `role_assignment` | user_id, role_id, org_unit_id (Scope), include_descendants, valid_from/to, granted_by | 02 |
| `measure` | id, org_unit_id, campaign_id?, category_id?, title, description, owner_text, due_date, status, created_by | 03/08 |
| `measure_event` | measure_id, at, kind, from_status, to_status, by | Historie |
| `audit_event` | seq, at, actor_user_id, action, object_ref, details(JSON), prev_hash, hash | 02 |

Teilnehmende tauchen in keiner dieser Tabellen auf (ORG-08, IAM-08).

## 3. Strukturabfragen

- **Stichtagsstruktur:** rekursive CTE über `org_unit_version` mit `valid_from ≤ d < valid_to`.
- **Kampagnenstruktur:** direkt aus `campaign_scope_node` (Pfad materialisiert; schnell).
- **Nachkommen-Prüfungen für Berechtigungen:** Closure-Tabelle `org_closure(ancestor, descendant, valid_from, valid_to)`,
  wird bei jeder Strukturänderung transaktional nachgeführt. Erwartete Grösse: < 10⁶ Zeilen bei 5 000 OE.

## 4. Mehrere Teams unabhängig von der Hierarchie (ORG-07)

Freie Zusammenstellungen werden als `analysis_group` modelliert. Sie sind **keine** Strukturknoten,
beeinflussen die Hierarchie nicht und unterliegen dem Freigabeverfahren in Dokument 07.
Matrixstrukturen (ein Team gehört fachlich zu einem Value Stream und disziplinarisch zu einer Abteilung)
werden im MVP über registrierte Auswertungsgruppen abgebildet.

> **Offene Entscheidung E-04:** Sollen zusätzlich mehrere parallele Hierarchien («Sichten», z. B.
> Linie und Value Streams) als gleichberechtigte Bäume unterstützt werden? Empfehlung: Datenmodell
> vorbereiten (`hierarchy_id` in `org_unit_version`), Funktion erst in Ausbaustufe 2. Jede weitere
> Sicht erhöht die Zahl überlappender Gruppen und damit die Unterdrückungsrate (Dokument 07).

## 5. Mandantenfähigkeit (ARC-02)

- `tenant_id` in allen fachlichen Tabellen, in allen Repository-Abfragen erzwungen (Architekturtest).
- Ausbaustufe: PostgreSQL Row-Level-Security je Mandant; Mandantenverwaltung via Betriebsrolle.
- Freigaberegister und Schwellenwerte sind je Mandant getrennt.
