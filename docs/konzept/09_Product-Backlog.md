# 09 – Aktualisiertes Product Backlog

Priorität: **M** = Muss (MVP), **S** = Soll (Stufe 2), **K** = Kann (Stufe 3).
Akzeptanzkriterien: siehe [Dokument 11](11_Akzeptanzkriterien.md) (Verweis AK-xx).
Reihenfolge innerhalb der Epics = empfohlene Umsetzungsreihenfolge.
Zuordnung zu Inkrementen: [Dokument 17](17_Inkrementplanung.md) (Inkrement 2 aufgeteilt in 2.1 Fragebogen, 2.2 Kampagnen, 2.3 Teilnahme, 2.4 Datenschutz-Prototyp). **v0.2:** Anpassungen gemäss Review PO (geänderte Prioritäten mit «(v0.2)» markiert).

## EP-01 Fundament und Betrieb (ARC)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-101 | Als Betrieb will ich die Anwendung mit `docker compose up` (App, PostgreSQL, Keycloak, Reverse Proxy) starten, damit sie vollständig selbst gehostet läuft. | M | AK-ARC-1 |
| US-102 | Als Entwicklungsteam wollen wir eine Jenkins-Pipeline als Code (Build, Tests, Scans, Image; Deploy-Stufen vorbereitet, ohne externe Infrastruktur vorauszusetzen). | M | AK-ARC-2 |
| US-108 | Lokale Entwicklung und Tests vollständig ohne Jenkins und ohne lokal installiertes JDK/Node (Docker). | M | AK-ARC-8 |
| US-109 | Synthetische Testdaten (Organisation mit Value Streams, Teams 3–20 Personen). | M | AK-ARC-9 |
| US-103 | Als Betrieb will ich Datenbankmigrationen versioniert und automatisch ausführen (Flyway). | M | AK-ARC-3 |
| US-104 | Als Betrieb will ich dokumentierte Backup-/Restore-Skripte mit Restore-Test. | M | AK-ARC-4 |
| US-105 | Als Betrieb will ich Health-, Readiness- und Metrik-Endpunkte (Prometheus-Format). | M | AK-NFR-6 |
| US-106 | Als Organisation will ich Mandanteinstellungen (Sprachen, k, Texte, Logos) konfigurieren. | M | AK-ARC-5 |
| US-107 | Als Betrieb will ich eine Helm-Chart-Variante. | S | – |

## EP-02 Organisationsstruktur (ORG)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-201 | OE-Typen mit mehrsprachigen Bezeichnungen konfigurieren. | M | AK-ORG-1 |
| US-202 | OE anlegen, umbenennen, unter beliebige OE hängen (beliebige Tiefe). | M | AK-ORG-2 |
| US-203 | OE mit Stichtag und Grund verschieben; Historie bleibt abrufbar. | M | AK-ORG-3 |
| US-204 | OE archivieren (keine neuen Kampagnen, Historie bleibt). | M | AK-ORG-4 |
| US-205 | Struktur zu einem Stichtag anzeigen. | M | AK-ORG-5 |
| US-206 | Teamgrössen-Band je OE pflegen (ohne Personendaten). | M | AK-ORG-6 |
| US-207 | Lineage (Split/Merge/Rename) erfassen. | S | AK-ORG-7 |
| US-208 | Struktur per CSV importieren/abgleichen. | S | – |
| US-209 | Parallele Hierarchien (Sichten) – Datenmodell in Inkrement 1 vorbereitet (`hierarchy_id`), Funktion später (E-04). | K | AK-ORG-8 |

## EP-03 Identität und Berechtigungen (IAM)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-301 | Anmeldung über OIDC (Keycloak), MFA für privilegierte Rollen. | M | AK-IAM-1 |
| US-302 | Rollen als Bündel von Katalogrechten konfigurieren. | M | AK-IAM-2 |
| US-303 | Rollen mit OE-Scope, Vererbung und Gültigkeit zuweisen; mehrere je Benutzer. | M | AK-IAM-3 |
| US-304 | Serverseitige Prüfung jedes Zugriffs (Default-Deny). | M | AK-IAM-4 |
| US-305 | SoD-Regeln 1–3 erzwingen. | M | AK-IAM-5 |
| US-306 | Hash-verkettetes Audit-Protokoll für Berechtigungs- und Konfigurationsänderungen, Ergebniszugriffe, Exporte; Export des Kettenkopfs für externe Verankerung (E-08 vorbereitet). | M | AK-IAM-6 |
| US-309 | SoD-5: Token-Ausgabe und Ergebniszugriff bei überschneidenden Geltungsbereichen unvereinbar, Mandanteinstellung standardmässig aktiv (v0.2, E-05). | M | AK-IAM-7 |
| US-310 | Ausnahmeverfahren SoD-5 mit protokollierter organisatorischer Freigabe (v0.2). | M | AK-IAM-8 |
| US-311 | Ausdrückliche historische Zuweisung auf Kampagnen-Schnappschuss (v0.2, E-06). | M | AK-IAM-9 |
| US-312 | Mandantenweite Zuweisungen (Scope «gesamter Mandant»). | M | AK-IAM-3 |
| US-313 | Kontrolliertes Verfahren zur Wiederherstellung/Änderung einer Identitätsbindung (Vier-Augen, Begründung, Audit) (E-28). **Inkrement 5; Voraussetzung für produktive Nutzung.** | M | – |
| US-318 | Verschärfung bestehender SoD-Konflikte erkennen: Der Vorher-Nachher-Vergleich im SodGuard vergleicht heute nur Konto und Regel. Zusätzlich müssen erkannt werden: zeitliche Vorverlagerung (früherer erster Stichtag), zusätzliche Konfliktzeiträume, zusätzlich betroffene Bereiche oder Zuweisungen. Vergleichsschlüssel um Stichtage/Intervalle und beteiligte Zuweisungen erweitern. **Vor Inkrement 3.** | M | AK-IAM-16 |
| US-319 | R-16: Bestehende SoD-Konflikte dürfen nicht zu unzulässigen Zugriffen führen. Konten mit aktuellem SoD-Konflikt erhalten keinen Ergebniszugriff (fail closed), bis der Konflikt bereinigt ist; Anzeige im SoD-Bericht. **Vor Freigabe des Ergebniszugriffs in Inkrement 3.** | M | AK-IAM-17 |
| US-314 | Bindungsmodi `SUBJECT`/`VERIFIED_EMAIL`/`USERNAME_DEV` (nur Entwicklung), Fail-closed-Start, Erfassung von `issuer`/`sub` (E-28). **Umgesetzt (N-5).** | M | AK-IAM-10 |
| US-315 | Recht `IAM_USER_ADMIN` und Rollenvorlage Benutzeradministration; globale Kontoverwaltung getrennt von Rollenvergabe (E-30a). **Umgesetzt (N-6).** | M | AK-IAM-11 |
| US-316 | Serialisierung invariantenrelevanter Änderungen; zeitliche Vergabegrenzen; SoD über künftige Stichtage; Ablehnung von Strukturänderungen mit SoD-Konflikt (N-1…N-3, E-30b). **Umgesetzt.** | M | AK-IAM-12, AK-IAM-13, AK-IAM-14 |
| US-317 | Exakte Benutzersuche mit Minimalantwort, Protokollierung und Abfragebegrenzung (N-7). **Umgesetzt** (Begrenzung je Instanz; gemeinsamer Zähler vor Skalierung). | M | AK-IAM-15 |
| US-307 | Vier-Augen-Prinzip für Ergebnisrollen (SoD-4). | S | – |
| US-308 | IdP-Gruppen auf Rollenzuweisungen abbilden. | S | – |

## EP-04 Fragebogen (FB)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-401 | Kernfragen mit stabiler ID, Kategorie, Skala, Polarität anlegen; Versionen erzeugen. **Umgesetzt (2.1).** | M | AK-FB-1 |
| US-402 | Kernfragebogen-Version veröffentlichen (danach unveränderlich). **Umgesetzt (2.1).** | M | AK-FB-2 |
| US-403 | Zusatzfragebogen je OE pflegen, je Frage «verbindlich für Untereinheiten». **Umgesetzt (2.1).** | M | AK-FB-3 |
| US-404 | Teamzusatzfragen pflegen. **Umgesetzt (2.1).** | M | AK-FB-3 |
| US-405 | Effektiven Fragebogen einer Befragungseinheit in der Vorschau sehen. **Umgesetzt (2.1).** | M | AK-FB-4 |
| US-406 | Versionen-Diff anzeigen. **Teilweise (2.1): Versionsübersicht mit allen Fassungen; kein zeichengenauer Text-Diff.** | S | – |
| US-407 | Vergleichbarkeitserklärung mit Vier-Augen (E-11). **Umgesetzt (2.1).** | M (v0.2) | AK-FB-5 |
| US-408 | Fragekategorien (Kern und je OE) mit mehrsprachigen Bezeichnungen und konfigurierbarer Reihenfolge verwalten (Inkrement 2.1). **Umgesetzt (2.1).** | M | AK-FB-6 |
| US-409 | Entwürfe von Fragen und Fragebogen bearbeiten; veröffentlichte Versionen unveränderlich; neue Version aus veröffentlichter erzeugen (Inkrement 2.1). **Umgesetzt (2.1).** | M | AK-FB-2, AK-FB-7 |
| US-410 | Nicht mehr benötigte Fragen und Kategorien archivieren (keine Aufnahme in neue Entwürfe, Historie bleibt) (Inkrement 2.1). **Umgesetzt (2.1).** | M | AK-FB-8 |
| US-411 | Reihenfolge der Fragen im Fragebogen konfigurieren (Inkrement 2.1). **Umgesetzt (2.1).** | M | AK-FB-6 |
| US-412 | Berechtigungen für Fragebogenverwaltung entlang der Hierarchie (Kern: QNR_EDIT_CORE mandantenweit; Zusatz: QNR_EDIT_SUPPLEMENT auf der OE) (Inkrement 2.1). **Umgesetzt (2.1).** | M | AK-FB-9 |

## EP-05 Kampagnen und Teilnahme (UM)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-501 | Berichtsperioden verwalten. | M | AK-UM-1 |
| US-502 | Kampagne mit Geltungsbereich (Teams, OE mit Nachkommen) im Assistenten anlegen. | M | AK-UM-2 |
| US-503 | Veröffentlichung friert Schnappschuss, Fragebogen, k und Regelversion ein. | M | AK-UM-3 |
| US-504 | Datenschutz-Vorprüfung (Kleinstteams, Tokenzahl, Personenmerkmale). | M | AK-UM-4 |
| US-505 | Tokens je Befragungseinheit erzeugen (PDF, CSV), nur Hash speichern. | M | AK-UM-5 |
| US-506 | Teilnahmeseite mit Transparenzinformationen und Token im URL-Fragment. | M | AK-UM-6 |
| US-507 | Abgabe in einer Transaktion: Zähler erhöhen, Token verbrauchen, nichts weiter speichern. | M | AK-UM-7 |
| US-508 | Laufende Kampagne: weder Ergebnisse noch Rücklauf noch Schwellenindikator (v0.2, E-09). | M | AK-DS-8 |
| US-509 | Kampagne schliessen → Standardfreigabe auslösen. | M | AK-DS-3 |
| US-510 | Zusammengelegte Befragungseinheit im Assistenten bilden. | S | – |
| US-511 | Erinnerungen und Serienmail-Versand über Drittstelle. | S | – |

## EP-06 Offenlegungsdienst (DS) – Kern des Datenschutzes

| ID | Story | Prio | AK |
|---|---|---|---|
| US-601 | Offenlegungsdienst als einziger Lesezugang zu Zählern (DB-Rechte + Architekturtest). | M | AK-DS-1 |
| US-602 | Algorithmus A (Standardfreigabe mit sekundärer Sperrung). | M | AK-DS-3 |
| US-603 | Globales, append-only Freigaberegister. | M | AK-DS-4 |
| US-604 | Algorithmus B für zusätzliche Gruppen. | M | AK-DS-5 |
| US-605 | Zusatzregeln Z-1…Z-10. | M | AK-DS-6 |
| US-606 | Angreifer-Simulator als Test-Suite. | M | AK-DS-7 |
| US-607 | Nächtlicher Invariantenjob mit Alarm. | M | AK-DS-9 |
| US-608 | Öffentliche, versionierte Regelbeschreibung. | M | AK-UM-6 |
| US-609 | Regel H1–H6 (Ausweisungsstufen, zwei Register, Kappung, Ableitungsprüfung, einheitlicher Status, Teilnahme nur für freigegebene Gruppen) – nach Freigabe E-19 (v0.2). | M | AK-DS-11, AK-DS-12 |
| US-610 | Externes Freigabe-Journal, Sperrmodus nach Restore, Rehydrierung (v0.2, E-27). | M | AK-DS-13 |
| US-611 | Verschlüsselter Eingangspuffer mit Verbuchung erst nach Abschluss (v0.2, E-26 – nach Entscheid). | M | AK-DS-14 |
| US-612 | Simulator-Erweiterung: CP-SAT-Ableitungsprüfung, Enumerations-Orakel, Export-/Kanalkombination, Teilnahmedifferenz, Statusgleichheit (v0.2). | M | AK-DS-7, AK-DS-15 |
| US-613 | Konfigurierbare Vorrangregel, bei Veröffentlichung eingefroren (v0.2, E-16). | M | AK-DS-3 |

## EP-07 Auswertung (REP)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-701 | Teamauswertung (Fragen, Kategorien, n, Rücklauf, Herkunft). | M | AK-REP-1 |
| US-702 | Hierarchische Aggregation mit exakter Arithmetik. | M | AK-REP-2 |
| US-703 | Umschalter gewichtet / gleichgewichtet (inkl. Einschränkung G\*). | M | AK-REP-3 |
| US-704 | Heatmap direkte Untereinheiten (Kernkategorien, Strukturreihenfolge). | M | AK-REP-4 |
| US-705 | Zeitreihe strukturtreu mit Kennzeichnung geänderter Zusammensetzung. | M | AK-REP-5 |
| US-706 | Export CSV/XLSX über den Offenlegungsdienst. | M | AK-REP-6 |
| US-707 | Freie Auswertungsgruppen (auch OE-übergreifend im Mandanten) beantragen/genehmigen/auswerten (v0.2: MVP). | M | AK-REP-7 |
| US-711 | Gespeicherte, wiederkehrende Auswertungsgruppen, je Kampagne neu geprüft (v0.2). | M | AK-REP-9 |
| US-712 | Value-Stream-Auswertung (als Hierarchieebene oder gespeicherte Gruppe) (v0.2). | M | AK-REP-10 |
| US-713 | Zeitreihen auf allen zulässigen Ebenen inkl. freier/gespeicherter Gruppen (v0.2). | M | AK-REP-5 |
| US-708 | Umgeschlüsselte Sicht auf heutige Struktur. | S | AK-REP-8 |
| US-709 | PDF-Bericht. | S | – |
| US-710 | Verschachtelte Gleichgewichtung. | K | – |

## EP-08 Massnahmen (MA)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-801 | Massnahme je OE erfassen, optional Kampagne/Kategorie. | M | AK-MA-1 |
| US-802 | Status-Workflow mit Historie. | M | AK-MA-2 |
| US-803 | Statusübersicht für übergeordnete Führung. | M | AK-MA-3 |
| US-804 | Mitarbeitenden-Freigabe ausgewählter Aggregate und Massnahmen über denselben Offenlegungsdienst (v0.2, E-10: MVP). | M | AK-MA-4 |

## EP-09 Dokumentation und Übergabe (ARC-05, ARC-07)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-901 | Installations-, Konfigurations-, Betriebs-, Backup/Restore- und Migrationshandbuch. | M | AK-ARC-4 |
| US-902 | Architekturdokumentation (arc42) und ADRs. | M | AK-ARC-6 |
| US-903 | Datenschutz-Dokumentation für Teilnehmende und Datenschutzstellen. | M | AK-UM-6 |
| US-904 | Übergabepaket (Lizenzen der Abhängigkeiten, SBOM, Build-Anleitung). | M | AK-ARC-6 |

## EP-10 Barrierefreiheit und Sprachen (NFR)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-1001 | WCAG 2.1 AA für Teilnahme- und Auswertungsseiten. | M | AK-NFR-4 |
| US-1002 | Texte externalisiert, DE vollständig. | M | AK-NFR-5 |
| US-1003 | FR/IT/EN vollständig. | S | – |

## EP-11 Sicherheit (NFR)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-1101 | OWASP ASVS Level 2 Selbstprüfung. | M | AK-NFR-3 |
| US-1102 | Rate-Limits Teilnahme und Gruppenprüfung, CSRF, CSP. | M | AK-NFR-3 |
| US-1103 | Externer Penetrationstest vor Produktivsetzung. | M | AK-NFR-3 |

## EP-12 Mandantenfähigkeit (ARC-02)

| ID | Story | Prio | AK |
|---|---|---|---|
| US-1201 | `tenant_id` in allen Tabellen und Abfragen (Architekturtest). | M | AK-ARC-7 |
| US-1202 | Row-Level-Security je Mandant. | K | – |
| US-1203 | Mandantenverwaltung. | K | – |

## Technische Spikes vor Sprint 1 (Vorschlag)

| ID | Spike | Ziel |
|---|---|---|
| SP-1 | Prototyp Algorithmus A/B + Angreifer-Simulator (ohne UI) | Risiko «Kernmechanismus» früh abbauen, Unterdrückungsraten mit realistischen Strukturen messen |
| SP-2 | Keycloak-Integration + Scope-Prüfung | IAM-07 früh verifizieren |
| SP-3 | Jenkins-Agent, Registry, Zielumgebung klären | Deploymentweg freilegen (O-01) |
