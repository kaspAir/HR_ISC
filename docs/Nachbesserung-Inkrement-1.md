# Nachbesserungsbericht Inkrement 1 (Review B-001 bis B-003)

**Datum:** 2026-12-11 · **Branch:** `fix/inkrement-1-review` · **Commit:** siehe §5
**Umfang:** ausschliesslich Korrekturen und Tests, keine neuen Produktfunktionen. Die exakte Kontosuche schliesst die durch B-001 entstehende Lücke bei bereichsbezogenen Zuweisungen (Auftrag B-001 Ziff. 4).
**Daten:** ausschliesslich synthetisch

## 1. Befunde und Korrekturen

### B-001 – Bereichsübergreifender Zugriff auf Benutzerkonten

**Befund bestätigt:**
- `listUsers`, `createUser` und `updateUser` prüften nur «`IAM_ASSIGN` irgendwo».
- Eine Bereichsadministration konnte alle Konten des Mandanten sehen (inkl. E-Mail) und beliebige Konten ändern oder deaktivieren, auch die mandantenweiter Rollen.

**Beabsichtigtes Modell (dokumentiert in [ADR-0008](adr/0008-kontosichtbarkeit-kontobindung-pruefabdeckung.md) §1 und Dok. 02 §3a):**

| Beziehung | Bedingung |
|---|---|
| **Sehen** | Mindestens eine wirksame Zuweisung des Kontos liegt im eigenen `IAM_ASSIGN`-Bereich. |
| **Verwalten** (ändern, deaktivieren, E-Mail einsehen) | Alle wirksamen Zuweisungen liegen im eigenen Bereich, oder das Konto wurde selbst erfasst und hat noch keine Zuweisung. |
| Mandantenweites `IAM_ASSIGN` | sieht und verwaltet alle Konten. |
| Fremde Konten | sind nur über den exakten Benutzernamen auffindbar, für Zuweisungen im eigenen Bereich (Matrixorganisation). |

**Korrekturen:**
1. Die Benutzerliste wird nach Sichtbarkeit gefiltert. Die E-Mail wird nur verwaltungsberechtigten Personen ausgeliefert. Neues Feld `manageable`.
2. Bei `PUT /api/iam/users/{id}` wird die Verwaltungsberechtigung je Konto geprüft. Für unbekannte Konten antwortet die API einheitlich mit 403.
3. Neues Feld `created_by` (Migration V3); neu erfasste Konten verwaltet nur die erfassende Person.
4. Neu: `GET /api/iam/users/lookup?username=…` liefert Minimalangaben ohne E-Mail.
5. Die Oberfläche zeigt «Deaktivieren» nur für verwaltbare Konten, gibt bei fremden Konten einen Hinweis und bietet die Suche per exaktem Benutzernamen.

**Vergleichbare Endpunkte (Ziff. 6):** Alle 26 API-Endpunkte wurden geprüft (Tabelle in ADR-0008). Zwei weitere Fehler desselben Typs wurden gefunden und behoben:
- Widerruf einer **vererbten** Zuweisung war mit Recht nur auf der Wurzeleinheit möglich. Jetzt ist das Recht auf dem ganzen Teilbaum nötig.
- **Verschieben** einer Einheit bewegte ihren ganzen Teilbaum, obwohl nur das Recht auf der Einheit selbst geprüft wurde. Jetzt ist das Recht auf allen Nachfahren nötig.

### B-002 – Erstbindung administrativer Konten

**Befund:** Die Bindung ging nur über den Benutzernamen. Zudem wurde ein **deaktiviertes** Konto zuerst gebunden und erst danach abgewiesen.

**Korrekturen:**
- Gebunden werden nur noch aktive Konten.
- Es gilt eine Bindungsfrist (Standard 14 Tage, konfigurierbar; eine erneute Freigabe durch die verwaltende Person verlängert sie).
- Ist eine E-Mail erfasst, muss das Token dieselbe, verifizierte Adresse tragen.
- Die Bindung ist atomar (bedingtes UPDATE).
- Abgewiesene Versuche werden ohne Token-Inhalt geloggt.
- Im Realm sind Benutzernamensänderung, E-Mail als Benutzername und doppelte E-Mail-Adressen ausdrücklich deaktiviert.
- Die Token-Prüfung (Aussteller, Zielgruppe, Laufzeit) ist separat testbar.

**Nachweis:** ADR-0008 §2 mit Testbelegen. Organisatorische Restvoraussetzung: Im IdP sind Benutzernamen eindeutig und nicht frei wählbar.

### B-003 – Vollständigkeit der Autorisierung

**Befunde:**
- Der Aspekt erfasste nur Klassen mit `@RestController`.
- Ob die Prüfung den angeforderten Bereich abdeckt, stellte er nicht fest; daraus entstand B-001.

**Korrekturen:**
- Der Aspekt erfasst zusätzlich `@Controller`. Ein Architekturtest erzwingt, dass Mappings nur in `@RestController`-Klassen stehen.
- Ein neuer Laufzeittest liest **alle registrierten** Endpunkte aus dem Handler-Mapping und prüft sie: ohne Anmeldung 401, ohne Zuweisung nie 2xx oder 5xx, keine Datenänderung.
- Bereichsunabhängige Prüfungen (`requireAnywhere`, `coveredUnits`, `authenticatedOnly`) sind nur an einer begründeten, abschliessenden Liste von Stellen zulässig. Jede neue Verwendung lässt den Build scheitern.
- Neu: `requireSubtree` für Operationen auf Teilbäumen.

**Dokumentierte Grenzen (ADR-0008 §3):**
- Der Aspekt prüft nur das Vorhandensein einer Prüfung, nicht ihren Inhalt.
- Er greift erst nach der Ausführung.
- Nicht-Controller-Endpunkte sind über die Security-Konfiguration geregelt.

## 2. Testnachweise (ausgeführt am 2026-12-11)

| Suite | vorher | nachher | Ergebnis |
|---|---|---|---|
| Backend Unit + Architektur | 22 | 28 | ✅ alle bestanden |
| Backend Integration | 45 | 61 | ✅ alle bestanden |
| Frontend (Vitest) + Typprüfung | 7 | 7 | ✅ bestanden |
| End-to-End (Playwright, echte Keycloak-Anmeldung) | 4 | 5 | ✅ bestanden (frische Umgebung, gehärteter Realm) |
| **Total** | **78** | **101** | **101 bestanden, 0 fehlgeschlagen** |

Die bisherigen 78 Testfälle sind unverändert enthalten und bestehen alle. Die Berechtigungsmatrix hat weiterhin 504 Prüfungen ohne Abweichung.

**Neue Tests (23):**

| Test | Fälle | Prüft |
|---|---|---|
| `UserScopeIT` | 7 | Zwei getrennte Bereiche A/B: Sichtbarkeit, keine Änderung/Deaktivierung fremder, gemeinsamer oder mandantenweiter Konten, E-Mail nur für Verwaltende, keine Existenzauskunft, neu erfasste Konten, exakte Suche und Zuweisung im eigenen Bereich, kein Widerruf im fremden Bereich, Widerruf vererbter Zuweisungen nur mit Teilbaumrecht, Verschieben nur mit Teilbaumrecht |
| `AccountLinkingIT` | 7 | Keine Übernahme gebundener Konten (auch nicht mit fremdem Aussteller), keine Bindung deaktivierter Konten, Bindungsfrist mit Verlängerung, Frist bei Neuanlage, E-Mail verifiziert und gleich, 8 parallele Erstanmeldungen ergeben genau eine Bindung, Token ohne bzw. mit unbekanntem Benutzernamen |
| `TokenValidatorTest` | 4 | Gültiges Token; fremder Aussteller, falsche Zielgruppe, abgelaufenes Token werden abgelehnt |
| `EndpointCoverageIT` | 2 | Alle 26 registrierten Endpunkte: Controller-Annotation, 401 ohne Anmeldung, nie 2xx/5xx ohne Recht, keine Datenänderung; Blockade ungeprüfter Endpunkte |
| `ArchitectureTest` (+2) | 2 | Mappings nur in `@RestController`; bereichsunabhängige Prüfungen nur an begründeten Stellen |
| E2E (+1) | 1 | Bereichsadministration sieht nur Konten ihres Bereichs, findet fremde Konten nur per exaktem Namen, kann sie nicht deaktivieren (Screenshot `14-bereichsadmin-fremdes-konto.png`) |

Protokollauszug:

```
Tests run: 28, Failures: 0, Errors: 0, Skipped: 0            (Unit + Architektur)
Endpunktabdeckung: 26 Endpunkte geprüft, 0 Befunde
Berechtigungsmatrix: 504 Prüfungen, 0 Abweichungen
Tests run: 61, Failures: 0, Errors: 0, Skipped: 0            (Integration)
BUILD SUCCESS
Tests 7 passed (7)                                           (Frontend)
5 passed (12.8s)                                             (E2E)
```

## 3. Geänderte Dateien

| Bereich | Dateien |
|---|---|
| Backend | `IamService` (Konto-Sichtbarkeit/-Verwaltung, Widerruf), `IamController` (DTO `manageable`, Suche), `IamRepository` (`created_by`, Bindungsfrist, bedingte Bindung), `UserResolver` (Erstbindung), `AuthorizationService` (`requireSubtree`), `OrgService` (Verschieben), `AuthorizationEnforcementAspect`, `SecurityConfig` (testbarer Validator), `TeamPulseProperties`, `application.yml`, Migration `V3__kontoverwaltung_und_bindung.sql` |
| Tests | neu: `UserScopeIT`, `AccountLinkingIT`, `EndpointCoverageIT`, `TokenValidatorTest`; erweitert: `ArchitectureTest`, `tools/e2e/admin.spec.ts` |
| Frontend | `api.ts`, `pages/UsersPage.tsx`, `styles.css` |
| Konfiguration | `deploy/keycloak/teampulse-realm.json` (Benutzernamensänderung u. a. deaktiviert) |
| Dokumentation | neu: ADR-0008, dieser Bericht, Screenshot 14; nachgeführt: ADR-0004, Dok. 02 §3a, Dok. 14 (E-28, neu E-30), Testbericht |

## 4. Offene Punkte

- E-28/E-30 sind umgesetzt, aber noch vom PO zu bestätigen.
- Restinformation durch die exakte Suche und durch «Benutzername vergeben»: Ob ein Benutzername existiert, ist ableitbar. Das ist akzeptiert; ein Rate-Limit folgt in Inkrement 5.
- Bei Anbindung eines zentralen IdP ist zu entscheiden, ob die E-Mail-Bindung verpflichtend wird oder ob eine unveränderliche Kennung vorab erfasst wird.

## 5. Commit-Referenz

Branch `fix/inkrement-1-review`, Commit siehe `git log` (im Abschlussbericht angegeben). Der Branch ist noch nicht in `main` zusammengeführt.
