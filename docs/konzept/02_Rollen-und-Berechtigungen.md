# 02 – Hierarchisches Rollen- und Berechtigungskonzept

Bezug: IAM-01…09, MA-03, ORG-07, REP-03, REP-12, DS-05/06

## 1. Modell

Berechtigung = **Recht** × **Geltungsbereich (OE)** × **Vererbung** × **Gültigkeit**.

```
user_account ──< role_assignment >── role ──< role_permission >── permission (Katalog im Code)
                      │
                      └── scope: org_unit_id, include_descendants, valid_from/to
```

- Ein Benutzer hat beliebig viele Zuweisungen (IAM-03).
- `include_descendants = true` vererbt auf alle *aktuell* untergeordneten OE (IAM-04).
- Der **Rechtekatalog** ist im Code fixiert (stabil, testbar). **Rollen** sind konfigurierbare Bündel
  von Rechten mit frei wählbaren Bezeichnungen (ARC-01). Die unten genannten Rollen sind
  Standardvorlagen, keine festen Rollen.

## 2. Rechtekatalog

| Recht | Beschreibung | Domäne |
|---|---|---|
| `SYS_OPERATE` | Systemkonfiguration, Betriebsparameter, Mandanteinstellungen (ohne Ergebnisse) | Technik |
| `ORG_READ` / `ORG_EDIT` | Struktur lesen / OE anlegen, ändern, verschieben, archivieren | Struktur |
| `IAM_ASSIGN` | Rollen im eigenen Geltungsbereich zuweisen (nur Rollen ≤ eigene Rechte) | Berechtigung |
| `IAM_ROLE_EDIT` | Rollen (Bündel von Katalogrechten) definieren und ändern (mandantenweit) | Berechtigung |
| `IAM_USER_ADMIN` | Globale Kontoverwaltung: Konten deaktivieren/reaktivieren, E-Mail und Identitätszuordnung (mandantenweit, E-30a) | Berechtigung |
| `RESULT_PUBLISH` | Ausgewählte freigegebene Aggregate und Massnahmen für Mitarbeitende freigeben (E-10) | Ergebnis |
| `QNR_EDIT_CORE` | Kernfragen/-fragebogen bearbeiten und veröffentlichen | Fragebogen |
| `QNR_EDIT_SUPPLEMENT` | Zusatzfragen für eine OE bearbeiten | Fragebogen |
| `CAMPAIGN_MANAGE` | Kampagnen planen, veröffentlichen, schliessen | Umfrage |
| `TOKEN_ISSUE` | Token-Pakete erzeugen und herunterladen | Umfrage |
| `RESULT_READ` | Freigegebene Ergebnisse im Geltungsbereich ansehen | Ergebnis |
| `RESULT_EXPORT` | Freigegebene Ergebnisse exportieren | Ergebnis |
| `GROUP_REQUEST` | Freie Auswertungsgruppe beantragen | Ergebnis |
| `GROUP_APPROVE` | Auswertungsgruppen genehmigen, Offenlegungsparameter vorschlagen | Datenschutz |
| `PRIVACY_CONFIG` | k und Offenlegungsregeln innerhalb der Mindestgrenzen ändern | Datenschutz |
| `MEASURE_EDIT` / `MEASURE_READ` | Massnahmen bearbeiten / einsehen | Massnahmen |
| `AUDIT_READ` | Audit-Protokoll einsehen | Revision |

## 3. Standardrollen (Vorlagen)

| Rolle | Rechte | Typischer Geltungsbereich |
|---|---|---|
| Technische Administration | `SYS_OPERATE` | Mandant (ohne Ergebnisse!) |
| Organisationsadministration | `ORG_*`, `IAM_ASSIGN`, `IAM_ROLE_EDIT` | Mandant |
| Benutzeradministration | `IAM_USER_ADMIN`, `ORG_READ` | Mandant |
| Fragebogenverantwortung Kern | `QNR_EDIT_CORE` | Wurzel-OE |
| Kampagnenverantwortung | `ORG_READ`, `CAMPAIGN_MANAGE`, `QNR_EDIT_SUPPLEMENT` | Bereich/Abteilung, vererbt |
| Führungsperson | `ORG_READ`, `RESULT_READ`, `RESULT_EXPORT`, `RESULT_PUBLISH`, `GROUP_REQUEST`, `MEASURE_*`, `QNR_EDIT_SUPPLEMENT` | eigene OE, vererbt |
| Teamleitung | `ORG_READ`, `RESULT_READ`, `RESULT_PUBLISH`, `MEASURE_*`, `QNR_EDIT_SUPPLEMENT` | eigenes Team |
| Token-Verteilung | `ORG_READ`, `TOKEN_ISSUE` (ohne Ergebniszugriff, SoD-5) | Bereich/Team |
| Datenschutzverantwortung | `GROUP_APPROVE`, `PRIVACY_CONFIG`, `AUDIT_READ` | Wurzel-OE |
| Revision | `AUDIT_READ`, `ORG_READ` | Wurzel-OE |

## 3a. Globale Benutzerkonten und bereichsbezogene Verwaltung (Nachbesserung B-001)

Konten sind mandantenweit eindeutig; Rechte entstehen nur über bereichsbezogene Zuweisungen. Eine Person mit
`IAM_ASSIGN` **sieht** ein Konto nur, wenn mindestens eine wirksame Zuweisung in ihrem Bereich liegt, und **verwaltet**
es (ändern, deaktivieren, E-Mail einsehen) nur, wenn alle wirksamen Zuweisungen in ihrem Bereich liegen oder sie es
erfasst hat und es noch keine Zuweisung hat; mandantenweites `IAM_ASSIGN` sieht und verwaltet alle Konten. Konten
anderer Bereiche werden nur über den exakten Benutzernamen gefunden (für Zuweisungen im eigenen Bereich).
Einzelheiten und Begründung: [ADR-0008](../adr/0008-kontosichtbarkeit-kontobindung-pruefabdeckung.md).

## 4. Trennung technische Administration / Ergebniszugriff (IAM-06)

Erzwungene **Unvereinbarkeitsregeln** (Separation of Duties), serverseitig bei jeder Zuweisung geprüft:

| Regel | Inhalt |
|---|---|
| SoD-1 | `SYS_OPERATE` ist mit `RESULT_READ`/`RESULT_EXPORT` unvereinbar (gleicher Benutzer, beliebiger Scope). |
| SoD-2 | `PRIVACY_CONFIG` ist mit `RESULT_READ` im selben Scope unvereinbar (wer Schwellen setzt, soll nicht davon profitieren). |
| SoD-3 | `IAM_ASSIGN` darf keine Rechte vergeben, die der Vergebende selbst nicht besitzt; Selbstzuweisung ist verboten. |
| SoD-4 | Änderungen an Rollen mit `RESULT_*` erfordern das Vier-Augen-Prinzip (zweite Person bestätigt). |
| SoD-5 | `TOKEN_ISSUE` ist mit `RESULT_READ`/`RESULT_EXPORT` unvereinbar, sofern sich die Geltungsbereiche überschneiden (Entscheid E-05). Mandanteinstellung `sod.tokenIssueVsResult` – Standard **aktiv**. Abweichung nur mit ausdrücklicher, protokollierter organisatorischer Freigabe (Ausnahmeverfahren ab Inkrement 3). |


Zwei Geltungsbereiche **überschneiden sich**, wenn eine OE von beiden abgedeckt wird (unter
Berücksichtigung der Vererbung in der Stichtagsstruktur). Mandantenweite Zuweisungen überschneiden
sich mit allen.

> **Entscheid E-05 (PO, v0.2):** Trennung von Token-Ausgabe und Ergebniszugriff bereits im MVP
> unterstützen (SoD-5), für den produktiven Betrieb grundsätzlich aktiv.

## 5. Entscheidungslogik (IAM-05)

Jeder schreibende und jeder ergebnisbezogene Zugriff ruft serverseitig
`authorize(user, permission, target, at)` auf:

```
authorize(u, p, target):
  scopes = { (oe, inherit) | assignment a von u gültig heute, p ∈ rechte(a.role) }
  für Ziel = einzelne OE x:
      erlaubt ⇔ ∃ (oe, inherit) ∈ scopes: oe = x ∨ (inherit ∧ oe ist Vorfahre von x in Stichtagsstruktur)
  für Ziel = Auswertungsgruppe G (Menge von Befragungseinheiten):
      erlaubt ⇔ ∀ x ∈ G: erlaubt(x)          # ORG-07/REP-03: keine Gruppen über Scope-Grenzen
```

- Umsetzung: Spring-Security-Methodensicherheit + domänenspezifischer `AuthorizationService`;
  **Default deny**; Controller ohne explizite Prüfannotation scheitern im Architekturtest.
- Ergebniszugriffe prüfen **zuerst** die Berechtigung, **dann** die Offenlegung (Dokument 07).
  Beide Prüfungen sind unabhängig: Berechtigung beantwortet «darf diese Person das sehen?»,
  Offenlegung «darf das überhaupt irgendwer sehen?».

> **Entscheid E-06 (PO, v0.2):** Historische Zugriffsrechte richten sich nach der **aktuellen
> Verantwortung** (heutige Struktur). Abweichende Zugriffsrechte (z. B. frühere Führungsperson auf
> ihre damaligen Teams) werden **ausdrücklich** als historische Zuweisung vergeben
> (`role_assignment` mit Bezug auf Kampagnen-Schnappschuss; ab Inkrement 3). Historische
> Berechnungen bleiben strukturtreu (Schnappschuss).

**Mandantenweite Zuweisung:** `org_unit_id = NULL` bedeutet «gesamter Mandant» (alle Wurzeln).
Sie wird u. a. für Rollen benötigt, die Wurzel-OE anlegen, Rollen definieren oder das Audit lesen.

## 6. Identity Provider (IAM-07)

- Die Anwendung authentifiziert **ausschliesslich über OpenID Connect** (Authorization Code + PKCE).
- MVP: mitgelieferter, selbst gehosteter **Keycloak** als IdP (Open Source, ARC-04/06).
- Später: Umstellung auf zentralen IdP der Organisation durch Konfiguration (Issuer, Client-ID,
  Claim-Mapping). Benutzer werden über (`issuer`, `sub`) identifiziert, nicht über E-Mail.
- **Autorisierung bleibt in TeamPulse**, weil Rechte an OE gebunden sind. Optional können
  IdP-Gruppen auf Rollenzuweisungen abgebildet werden (Ausbaustufe).
- MFA wird im IdP erzwungen (Keycloak: OTP/WebAuthn) für alle Rollen mit `RESULT_*`, `IAM_*`, `PRIVACY_*`.

> **Entscheidung E-07 (Empfehlung):** Keine lokalen Passwörter in TeamPulse selbst; Keycloak im MVP.
> Vorteil: IAM-07 ist ab Tag 1 erfüllt; Wechsel des IdP ohne Codeänderung.

## 7. Teilnahme ohne Konto (IAM-08)

Der Teilnahmepfad (`/t/…`) ist ein separater, unauthentifizierter Endpunkt mit eigenem Rate-Limit.
Der Token wird im **URL-Fragment** (`/t/#<token>`) verteilt; das Fragment wird vom Browser nicht an
den Server übertragen und erscheint deshalb in keinem Proxy- oder Webserverlog. Die Seite liest
es per JavaScript und sendet es im Request-Body.

## 8. Protokollierung von Berechtigungsänderungen (IAM-09)

- Jede Rollen-, Zuweisungs-, Schwellen- und Gruppenänderung erzeugt einen `audit_event`
  (Akteur, Zeit, Objekt, Vorher/Nachher).
- Hash-Verkettung (`hash = H(prev_hash ‖ event)`) macht nachträgliche Manipulation erkennbar;
  tägliche Verankerung des Kettenkopfs in einer externen Ablage (z. B. Ticket/Signatur) – E-08.
- **Nicht protokolliert** werden: Token-Prüfungen, Abgaben, Zeitpunkte von Abgaben, IP-Adressen
  der Teilnahme. Damit kann das Audit-Protokoll die Anonymität nicht beeinträchtigen.
- Ergebnisansichten und Exporte werden protokolliert (wer hat welche Gruppe gesehen/exportiert) –
  das betrifft nur administrative Benutzer.
