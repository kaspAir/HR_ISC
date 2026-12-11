# ADR-0008: Sichtbarkeit globaler Konten, Absicherung der Kontobindung, Grenzen der Prüfabdeckung (B-001…B-003)

- **Status:** angenommen
- **Datum:** 2026-12-11
- **Anlass:** Review Inkrement 1, Befunde B-001 bis B-003
- **Ergänzt:** ADR-0004

## 1. Berechtigungsmodell für globale Benutzerkonten (B-001)

Benutzerkonten sind **mandantenweit eindeutig**. Ein Konto selbst trägt keine Rechte; Rechte entstehen ausschliesslich durch **bereichsbezogene Zuweisungen**. Die vergebende Person P (mit `IAM_ASSIGN`) steht deshalb in einer von drei Beziehungen zu einem Konto K:

| Beziehung | Bedingung | Was P mit K darf |
|---|---|---|
| **verwalten** | P hat `IAM_ASSIGN` mandantenweit, **oder** jede wirksame Zuweisung von K liegt in P's `IAM_ASSIGN`-Bereich (bei vererbten Zuweisungen inkl. Teilbaum), **oder** K hat keine wirksame Zuweisung und P hat K erfasst | sehen inkl. E-Mail; Name, E-Mail und Status ändern; deaktivieren |
| **sehen** | P verwaltet K, **oder** mindestens eine wirksame Zuweisung von K liegt in P's Bereich | in der Liste sehen (ohne E-Mail); Zuweisungen in P's Bereich sehen, vergeben, widerrufen |
| **finden** | exakter Benutzername bekannt (`GET /api/iam/users/lookup`) | Minimalangaben (ohne E-Mail), um K in P's Bereich eine Rolle zuzuweisen (Matrixorganisation) |

Folgerungen:
- Eingeschränkte Administratorinnen und Administratoren können Konten, die **auch ausserhalb** ihres Bereichs Rechte haben, weder ändern noch deaktivieren. Die Deaktivierung wirkt global, deshalb ist sie der mandantenweiten bzw. vollständig zuständigen Verwaltung vorbehalten.
- Für Unbekannte antwortet `PUT /api/iam/users/{id}` einheitlich mit 403, ohne Existenzauskunft.
- Neue Konten erhalten `created_by`. Ohne Zuweisung verwaltet sie nur die erfassende Person bzw. die mandantenweite Verwaltung.
- Der Widerruf einer vererbten Zuweisung verlangt dieselbe Abdeckung wie ihre Vergabe, also `IAM_ASSIGN` auf dem ganzen Teilbaum.

**PO-Entscheide E-30 und E-30a (umgesetzt, N-6, N-7):** Neues Katalogrecht `IAM_USER_ADMIN` und Rollenvorlage
«Benutzeradministration» (`USER_ADMIN`); die globale Kontoverwaltung ist von der Rollenvergabe (`IAM_ASSIGN`) getrennt.
Mandantenweites `IAM_ASSIGN` sieht alle Konten und darf Anzeigenamen ändern, aber weder deaktivieren noch E-Mail oder
Identität ändern. Die Bootstrap-Administration erhält zusätzlich `USER_ADMIN`.
- Die **Deaktivierung/Reaktivierung** eines Kontos und die Änderung **bindungsrelevanter Felder** (E-Mail, `issuer`/`sub`) sind
  nur mit mandantenweitem `IAM_USER_ADMIN` möglich. Bereichsadministrationen verwalten Rollen in ihrem Bereich und
  dürfen den Anzeigenamen vollständig verwalteter Konten ändern. Eine bestehende Bindung ist unveränderlich
  (`409 BINDING_LOCKED`; Änderung nur über US-313).
- Exakte Suche: Eingaben ausserhalb des Benutzernamenformats werden abgelehnt (400, damit keine Wildcards/Teilsuchen);
  SQL-Gleichheit; Antwort nur `id`, `username`, `displayName`; jede Suche wird als `USER_LOOKUP` mit handelnder Person,
  gefundenem Konto (ID) und `found` protokolliert – ohne Suchbegriff; Begrenzung 30 Suchen je Person und Stunde
  (`TP_LOOKUP_LIMIT_PER_HOUR`), danach 429.

**Restinformation:** Die exakte Suche und die Meldung «Benutzername bereits vergeben» verraten, ob ein Benutzername existiert. Das ist akzeptiert, weil Benutzernamen administrativer Konten keine Teilnehmenden betreffen. Mit Rate-Limit (Inkrement 5) wird es weiter begrenzt.

## 2. Erstbindung an die OIDC-Identität (B-002)

**Bedrohung:** Jemand meldet sich beim IdP mit dem Benutzernamen eines vorab erfassten, noch nicht gebundenen Kontos an und übernimmt es.

**Nachweis, dass eine Übernahme nicht möglich ist:**

1. Das Token muss vom konfigurierten IdP stammen: Signatur über JWKS, `iss` gleich dem konfigurierten Aussteller, `aud` enthält `teampulse-api`, Ablaufzeit gültig. Geprüft in `TokenValidatorTest`; die Signatur prüft Spring Security.
2. Ein **gebundenes** Konto wird nur über (`iss`, `sub`) gefunden. Eine andere Identität mit gleichem Benutzernamen, auch mit gleichem `sub` eines anderen Ausstellers, erhält 403 (`AccountLinkingIT`).
3. Für die **Erstbindung** gelten kumulativ:
   - Das Konto ist ungebunden und aktiv. Deaktivierte Konten werden nicht gebunden.
   - Die Bindungsfrist (Standard 14 Tage, `TP_LINK_VALIDITY_DAYS`) ist nicht abgelaufen. Eine erneute Freigabe durch die verwaltende Person verlängert die Frist.
   - Ist eine E-Mail-Adresse erfasst, muss das Token dieselbe, vom IdP **verifizierte** Adresse tragen.
4. Die Bindung ist ein **bedingtes, atomares UPDATE** (`where subject is null and status = 'ACTIVE' and Frist gültig`). Bei gleichzeitigen Erstanmeldungen gewinnt genau eine Identität (Test mit 8 parallelen Anmeldungen).
5. Jede Bindung erscheint im Audit-Protokoll (`USER_LINKED`) und in der Oberfläche («noch nie angemeldet» bzw. verknüpft). Abgewiesene Versuche werden ohne Token-Inhalt geloggt.

**Verbleibende Voraussetzung (organisatorisch):** Der Benutzername im IdP darf nur der berechtigten Person zugeordnet und nicht frei wählbar sein. Im Realm sind Selbstregistrierung und Änderung des Benutzernamens deaktiviert. Bei einem zentralen IdP mit veränderlichen oder wiederverwendbaren Benutzernamen ist für die Vorab-Erfassung eine unveränderliche Kennung zu verwenden oder die E-Mail-Bindung verpflichtend zu machen (Konfigurationsentscheid vor der Anbindung).

## 2a. PO-Entscheid E-28 (Zwischenreview) – umgesetzt (N-5)

| Modus (`teampulse.security.binding-mode`) | Erstbindung | Zulässig |
|---|---|---|
| `SUBJECT` (Standard, bevorzugt) | nur wenn das Token genau die vorab erfassten `issuer`/`sub` trägt | überall |
| `VERIFIED_EMAIL` | vorab erfasste E-Mail (Pflicht) = verifizierte E-Mail im Token eines vertrauenswürdigen Ausstellers | überall |
| `USERNAME_DEV` | Benutzername (heutiges Verfahren) | nur bei `teampulse.environment=development`; sonst verweigert die Anwendung den Start (fail closed) |

Umgesetzt in `BindingPolicy` (Startprüfung, fail closed; zusätzlich: synthetische Testdaten nur in `development`; eine
konfigurierte Bootstrap-Administration muss im gewählten Modus bindbar sein) und `UserResolver`. Die lokale Compose-Umgebung
setzt ausdrücklich `TP_ENVIRONMENT=development` und `TP_BINDING_MODE=USERNAME_DEV`; ohne Konfiguration gilt
`production`/`SUBJECT`. Atomare Bindung, Frist und Statusprüfung gelten in allen Modi. `issuer`, `sub` und E-Mail sind bindungsrelevant und nur
mandantenweit änderbar (E-30). Neu im Backlog sind US-313 (kontrollierte Wiederherstellung bzw. Änderung einer Bindung,
Vier-Augen-Prinzip) und US-314 (Bindungsmodi). Beurteilung: `docs/Beurteilung-Zwischenreview-Inkrement-1.md`.

## 3. Vollständigkeit der Autorisierung (B-003)

**Was der Mechanismus leistet:**
- Der Aspekt erfasst alle öffentlichen Methoden von Klassen mit `@RestController` oder `@Controller`.
- Ein Architekturtest erzwingt, dass Request-Mappings nur in `@RestController`-Klassen stehen.
- `EndpointCoverageIT` liest **alle zur Laufzeit registrierten** `/api`-Endpunkte aus dem Handler-Mapping, aktuell 26, und prüft:
  - ohne Anmeldung 401
  - mit gültigem Konto ohne Zuweisung nie 2xx oder 5xx
  - danach unveränderte Datenbestände

**Was er nicht leistet (Grenzen):**
1. Er stellt nur fest, **dass** geprüft wurde, nicht **ob die Prüfung den angeforderten Bereich abdeckt**. Genau das war die Ursache von B-001.
   - Gegenmassnahme: Prüfungen ohne konkreten Zielbereich (`requireAnywhere`, `coveredUnits`, `authenticatedOnly`) sind nur an einer im Architekturtest **abschliessend aufgeführten und begründeten** Liste von Stellen zulässig. Jede neue Verwendung lässt den Build scheitern, bis sie begründet ist.
   - Operationen auf einem Teilbaum (Verschieben, Widerruf vererbter Zuweisungen) prüfen neu alle betroffenen Einheiten (`requireSubtree`).
2. Er greift erst **nach** der Ausführung. Schreibende Dienste prüfen deshalb vor jeder Änderung. `EndpointCoverageIT` weist nach, dass unberechtigte Aufrufe nichts verändern.
3. Endpunkte ausserhalb von Controllern (z. B. Actuator) sind nicht erfasst. Sie werden in der Security-Konfiguration geregelt: nur `health` ist offen, alles andere `denyAll`.
4. Die **inhaltliche** Richtigkeit je Endpunkt (richtiges Recht, richtiger Bereich) belegen weiterhin die fachlichen Tests: die Berechtigungsmatrix, `UserScopeIT` und `AuthorizationIT`.

## Überprüfte vergleichbare Endpunkte (B-001, Ziff. 6)

| Endpunkt | Befund | Massnahme |
|---|---|---|
| `GET/POST/PUT /api/iam/users` | Fehler B-001 | korrigiert (§1) |
| `POST /api/iam/assignments/{id}/revoke` | vererbte Zuweisung mit Recht nur auf der Wurzeleinheit widerrufbar | Teilbaumprüfung |
| `POST /api/org/units/{id}/move` | verschob ganzen Teilbaum mit Recht nur auf der Einheit | Teilbaumprüfung |
| `GET /api/iam/assignments` | bereits nach Bereich gefiltert | – |
| `GET /api/org/units` | bereits nach Bereich gefiltert | – |
| `GET /api/iam/roles`, `/permissions`, `/api/org/types` | Mandantenkonfiguration ohne Bereichsbezug | bewusst, im Architekturtest begründet |
| `POST /api/iam/assignments` | prüft Zielbereich und Teilbaum bereits | – |
| `PUT /api/org/units/{id}`, `/archive`, `/history` | betreffen nur die Einheit selbst; Archivieren setzt archivierte Untereinheiten voraus | – |
| `/api/audit/*`, `/api/iam/sod-report`, Rollen- und Typänderungen | mandantenweit geprüft | – |
