# Beurteilung Zwischenreview Nachbesserungen Inkrement 1

**Datum:** 2026-12-11
**Branch:** `fix/inkrement-1-review`. Review-Stand für das unabhängige Code-Review ist Commit `ee93a1e`, gepusht. Dieses Dokument ist eine reine Dokumentationsergänzung.
**Status:** Beurteilung und Vorschläge. **Keine Codeänderungen**; die Umsetzung erfolgt nach Rückmeldung des PO.

## 1. Repository (Ziffer 1)

| Prüfung | Ergebnis |
|---|---|
| Secret-Scan (gitleaks, alle Commits aller Branches) | «no leaks found» |
| Lokale Passwörter aus `.env` in der Git-Historie | keine Fundstelle |
| E-Mail-Adressen im Inhalt | nur synthetische Adressen `@teampulse.invalid` (RFC 2606) und die Attribution `noreply@anthropic.com` |
| Personendaten im Inhalt | keine. Alle Benutzer und Organisationen sind synthetisch und als solche gekennzeichnet. |
| Reale Personendaten in **Metadaten** | Name und E-Mail des PO als Commit-Autor, bereits seit dem Push von `main` öffentlich. Hinweis: Wer das nicht möchte, kann künftig eine GitHub-`noreply`-Adresse als Autoren-E-Mail verwenden. Bestehende Commits zu ändern würde die Historie umschreiben; das wird nicht empfohlen. |
| Push | `fix/inkrement-1-review` → `ee93a1e`. Kein Merge nach `main`. |

## 2. Entscheid E-28 – Erstbindung: Beurteilung und Auswirkungen

**Beurteilung:**
- Die Bedingungen sind fachlich richtig und umsetzbar.
- Die heutige Umsetzung erfüllt sie **teilweise**:
  - Atomare Bindung, Frist und Statusprüfung sind vorhanden.
  - Mit erfasster E-Mail ist eine verifizierte Adresse Pflicht.
  - **Ohne** E-Mail genügt jedoch der Benutzername. Das ist künftig nur noch in der Entwicklung zulässig.
- Die direkte Vorab-Zuordnung über (`issuer`, `sub`) fehlt noch.

**Vorgeschlagene Umsetzung (nächste Freigabe):**

1. **Bindungsmodus als Betriebskonfiguration** `teampulse.security.binding-mode`:

   | Modus | Bedingung für die Erstbindung | Zulässig |
   |---|---|---|
   | `SUBJECT` (bevorzugt) | Das Konto wird mit `issuer` und `sub` erfasst; das Token muss genau diese Werte tragen. Damit entfällt die eigentliche «Erstbindung». | überall |
   | `VERIFIED_EMAIL` | Erfasste E-Mail ist Pflicht; das Token muss dieselbe Adresse mit `email_verified = true` tragen. Der Aussteller muss in einer Liste vertrauenswürdiger IdP stehen. | überall |
   | `USERNAME_DEV` | wie heute (Benutzername) | **nur** mit `teampulse.environment=development` |

   - Die Anwendung verweigert den Start, wenn `USERNAME_DEV` ohne Entwicklungskennzeichen konfiguriert ist (fail closed).
   - Der Standard ohne Konfiguration ist `SUBJECT`.
   - Die lokale Compose-Umgebung setzt ausdrücklich `development` und `USERNAME_DEV`.
2. **Beibehalten:** atomare Bindung, Bindungsfrist, Prüfung des Kontostatus.
3. **Erfassung:**
   - `POST /api/iam/users` erhält die optionalen Felder `issuer` und `subject`. Diese dürfen nur mit mandantenweitem Recht gesetzt werden.
   - Ist `subject` erfasst, wird nie über Benutzername oder E-Mail gebunden.
4. **Backlog (neu):**
   - **US-313** Kontrolliertes Verfahren zur Wiederherstellung bzw. Änderung einer Identitätsbindung: Antrag, Vier-Augen-Freigabe durch zwei mandantenweite Benutzeradministrationen, Begründung, Audit, sofortige Wirkung auf laufende Sitzungen.
   - **US-314** Bindungsmodi gemäss Ziff. 1.

**Auswirkungen auf die ADR:**
- **ADR-0004 Ziff. 3:** «Konten werden vorab über den Benutzernamen erfasst» gilt nur noch für die Entwicklungsumgebung. Für den produktiven Betrieb gilt die Zuordnung über `issuer`/`sub` oder über eine verifizierte E-Mail eines vertrauenswürdigen IdP. Nachgeführt.
- **ADR-0008 §2:** Ergänzt um die Bindungsmodi, den Fail-closed-Start und US-313. Nachgeführt.

## 3. Entscheid E-30 – Benutzerverwaltung: Beurteilung und Auswirkungen

**Beurteilung:**
- Die Abweichung ist sinnvoll: Die Deaktivierung wirkt organisationsweit und gehört deshalb in eine mandantenweite Zuständigkeit.
- **Heutige Umsetzung weicht ab.** Eine Bereichsadministration, die **alle** Zuweisungen eines Kontos verantwortet oder das Konto selbst erfasst hat, kann es heute deaktivieren.

**Zusätzlicher Befund aus der Beurteilung (Vorschlag):** Eine Bereichsadministration kann heute bei vollständig verwalteten Konten auch die **E-Mail-Adresse** ändern. Seit E-28 ist die E-Mail ein Bindungsmerkmal. Würde sie bei einem noch nicht gebundenen Konto geändert, könnte das die Erstbindung auf eine andere Identität umlenken. Deshalb sollen auch bindungsrelevante Felder (E-Mail, `issuer`/`sub`) nur mandantenweit änderbar sein.

**Vorgeschlagene Umsetzung:**

| Aktion | Bereichsadministration (`IAM_ASSIGN` im Bereich) | Mandantenweite Benutzeradministration |
|---|---|---|
| Konten sehen (nach §1 ADR-0008) | ja (eingeschränkt) | alle |
| Rollen im eigenen Bereich vergeben/entziehen | ja | ja |
| Anzeigename ändern | ja, für vollständig verwaltete Konten | ja |
| **E-Mail, Identitätsbindung ändern** | **nein** | ja |
| **Konto deaktivieren/reaktivieren** | **nein** | ja |
| Konto erfassen | ja (ohne Bindungsmerkmale; im Produktivmodus ist eine Bindung erst nach Ergänzung durch die mandantenweite Administration möglich) | ja |

- «Mandantenweite Benutzeradministration» bedeutet im MVP `IAM_ASSIGN` mit Geltungsbereich «gesamter Mandant». Ein eigenes Katalogrecht `IAM_USER_ADMIN` ist möglich, wenn der PO eine Trennung von Rollenvergabe und Kontoverwaltung wünscht.
  > **Offene Teilentscheidung E-30a:** eigenes Recht `IAM_USER_ADMIN` – ja/nein. Empfehlung: ja. Damit lässt sich die Kontoverwaltung später einer anderen Stelle übertragen als die Rollenvergabe.
- **Exakte Benutzersuche – Abgleich mit den Bedingungen:**

  | Bedingung | Heute | Vorschlag |
  |---|---|---|
  | Keine Wildcards oder Teilsuchen | erfüllt (SQL-Gleichheit, Kleinschreibung normalisiert), aber **nicht getestet** | Test mit `%`, `_`, `*`, Teilstring und Gross-/Kleinschreibung; zusätzlich Ablehnung von Eingaben, die nicht dem Benutzernamenformat entsprechen |
  | Keine unnötigen Personendaten | gibt `id`, `username`, `displayName`, `status`, `linked`, `manageable` aus | auf `id`, `username`, `displayName` reduzieren; Status und Bindungsstand sind für eine Zuweisung nicht nötig |
  | Begrenzung der Abfragehäufigkeit | fehlt | vor produktiver Nutzung (Inkrement 5): z. B. 30 Suchen pro Person und Stunde, danach 429 |
  | Nachvollziehbarkeit | Suchen werden nicht protokolliert | Audit-Eintrag `USER_LOOKUP` mit suchender Person, Suchbegriff und Ergebnis (gefunden/nicht gefunden) |

  Die Anonymität der Umfrageteilnehmenden ist nicht berührt: Teilnehmende besitzen keine Konten.

**Auswirkungen auf die ADR:** ADR-0008 §1 nachgeführt (Deaktivierung und Bindungsmerkmale nur mandantenweit; Bedingungen für die Suche).

## 4. Ergänzende Prüfszenarien – Abdeckung

Legende: ✅ hinreichend abgedeckt · ◐ teilweise · ❌ nicht abgedeckt

| Nr. | Szenario | Abdeckung heute | Beurteilung | Vorschlag |
|---|---|---|---|---|
| 1 | Gleichzeitige Vergabe unvereinbarer Rollen durch zwei Administratoren | ❌ | **Echte Lücke im Code, nicht nur im Test.** Die SoD-Prüfung in `assign` liest die bestehenden Zuweisungen ohne Sperre. Zwei gleichzeitige Transaktionen sehen je den alten Zustand und fügen beide ein; so entsteht ein SoD-Verstoss. Der SoD-Bericht würde ihn nachträglich zeigen. | Sperre je Zielkonto (Advisory-Lock auf `user:<id>`) vor der SoD-Prüfung; Test mit zwei parallelen Vergaben (TOKEN_ISSUE und RESULT_READ, überschneidend), genau eine erfolgreich |
| 2 | Vergabe über die eigene zeitliche Berechtigung hinaus | ❌ | **Echte Lücke.** Geprüft wird nur, ob das eigene Recht **heute** gilt. Wer bis 31.01. berechtigt ist, kann unbefristet vergeben. | Regel: Gültigkeit der neuen Zuweisung ⊆ Gültigkeit des eigenen deckenden Rechts (inkl. Bereich). Sonst 409 `VALIDITY_EXCEEDS_GRANTOR`. Tests für unbefristet, längeres Ende und späteren Beginn. |
| 3 | SoD-Konflikte durch organisatorische Veränderungen | ◐ | Der SoD-Bericht erkennt bestehende Konflikte; getestet ist nur der Weg über die Mandanteinstellung. Strukturänderungen (Verschieben/Anlegen) prüfen keine SoD. Ein Verschieben kann TOKEN_ISSUE- und RESULT_READ-Bereiche zur Überschneidung bringen. Wirksam wird das erst mit Ergebnisdaten (ab Inkrement 3). | Strukturänderung prüft SoD für alle betroffenen Konten an allen Stichtagen ab Wirkung. Empfehlung: ablehnen mit 409 und Liste der Konflikte; Alternative: zulassen und warnen. **Teilentscheid E-30b.** Test: Verschieben eines Teams unter einen Bereich mit TOKEN_ISSUE, dessen Teamleitung RESULT_READ hat. |
| 4 | Berechtigungsprüfung bei künftig wirksamen Strukturänderungen | ◐ | Getestet sind Struktur und Zyklen ab künftigem Stichtag. **Nicht getestet** ist, dass Rechte heute nach heutiger Struktur gelten und ab dem Stichtag nach neuer. Die Implementierung nutzt immer den heutigen Schnappschuss, was korrekt ist, aber nicht nachgewiesen. Ebenso offen: SoD-Konflikte, die erst ab einem künftigen Stichtag entstehen (Szenario 3). | Testuhr (steuerbare `Clock` im Testkontext) und Test, der eine künftige Verschiebung anlegt, die Uhr vorstellt und die Rechte vor und nach dem Stichtag prüft |
| 5 | Unberechtigte Erstbindung eines noch nicht gebundenen Kontos | ◐ | `AccountLinkingIT` deckt ab: Status, Frist, E-Mail, Parallelität, fremder Aussteller. Die neuen E-28-Bedingungen (Bindungsmodi, Fail-closed-Start) sind noch nicht umgesetzt und deshalb nicht getestet. | Tests je Bindungsmodus; Startverweigerung bei `USERNAME_DEV` ohne Entwicklungskennzeichen; Bindung über `sub` ignoriert Benutzername und E-Mail; E-Mail-Änderung nur mandantenweit (E-30) |
| 6 | Missbrauch der exakten Benutzersuche | ◐ | Getestet sind: Treffer, Nicht-Treffer, keine E-Mail. Nicht getestet sind Wildcards und Teilsuchen, das Rate-Limit (fehlt) und die Protokollierung (fehlt). | gemäss §3 |
| 7 | Widerruf während einer laufenden Sitzung | ✅ | Zuweisungen werden **pro Anfrage** neu geladen, es gibt keinen Rechte-Cache über Anfragen hinweg. `IamRulesIT.widerrufEntziehtZugriff` belegt: dasselbe Token erhält nach dem Widerruf sofort 403. Dasselbe gilt für die Deaktivierung (`AuthorizationIT`). | Ergänzend, nicht zwingend: Test mit Ablauf der Gültigkeit (`validTo`) per Testuhr. Hinweis: Das Token selbst bleibt beim IdP bis zum Ablauf (5 Minuten) gültig, verschafft aber keine Rechte. |
| 8 | Unberechtigte Änderung oder Deaktivierung globaler Konten | ◐ | `UserScopeIT` deckt Fremd-, Gemeinsam- und Mandantenkonten sowie Unbekannte ab. **Nach E-30** muss zusätzlich gelten: Auch vollständig verwaltete bzw. selbst erfasste Konten darf eine Bereichsadministration **nicht** deaktivieren und deren E-Mail **nicht** ändern. Das heutige Verhalten und zwei Tests (`fremdeKontenWederAendernNochDeaktivieren`, `neuErfassteKontenVerwaltetNurDieErfassendePerson`) widersprechen dem und sind anzupassen. | Anpassung gemäss §3 und Tests für alle Felder × Rollen |

**Zusammenfassung:**
- Hinreichend abgedeckt ist nur Szenario 7.
- Die Szenarien 1 und 2 sind **echte Berechtigungslücken im Code** und sollten vor dem Abschluss von Inkrement 1 behoben werden.
- Die Szenarien 3, 4, 5, 6 und 8 erfordern Ergänzungen. Teilweise hängen sie von den Entscheiden E-28, E-30, E-30a und E-30b ab.

## 5. Vorschlag für die nächste Nachbesserungsrunde (nach Freigabe durch den PO)

| Nr. | Inhalt | Szenario/Entscheid |
|---|---|---|
| N-1 | Sperre je Zielkonto bei Vergabe; Paralleltest | 1 |
| N-2 | Gültigkeit der neuen Zuweisung ⊆ Gültigkeit des eigenen Rechts | 2 |
| N-3 | SoD-Prüfung bei Strukturänderungen (gemäss E-30b) | 3 |
| N-4 | Steuerbare Testuhr; Tests für künftige Strukturänderungen und Ablauf von Zuweisungen | 4, 7 |
| N-5 | Bindungsmodi `SUBJECT`/`VERIFIED_EMAIL`/`USERNAME_DEV`, Fail-closed-Start, Erfassung von `issuer`/`sub` | E-28, 5 |
| N-6 | Deaktivierung und bindungsrelevante Felder nur mandantenweit (ggf. `IAM_USER_ADMIN`) | E-30, E-30a, 8 |
| N-7 | Suche: Minimalantwort, Formatprüfung, Audit `USER_LOOKUP`, Wildcard-Tests; Rate-Limit spätestens Inkrement 5 | E-30, 6 |

Geschätzter Aufwand: gering bis mittel (vor allem Tests). Keine neuen Produktfunktionen ausser der Erfassung von `issuer`/`sub` (N-5), die E-28 voraussetzt.

**Offene Teilentscheide für den PO:**
- **E-30a:** eigenes Recht `IAM_USER_ADMIN`
- **E-30b:** SoD-Konflikt bei Strukturänderung ablehnen oder warnen

E-19, E-26 und E-27 bleiben unverändert offen.
