# ADR-0004: Authentisierung über OIDC, Autorisierung in TeamPulse (IAM-01…09, E-07, E-28)

- **Status:** angenommen
- **Datum:** 2026-12-11

## Entscheid

1. **Authentisierung:**
   - Die API ist ein OAuth2-Resource-Server. Sie prüft die JWT-Signatur über den JWKS-Endpunkt im internen Netz, den Aussteller (externe URL) und die Zielgruppe `teampulse-api`.
   - Das Frontend nutzt den Authorization Code Flow mit PKCE (S256) als öffentlicher Client. Tokens liegen nur im `sessionStorage`.
2. **IdP:** Im MVP Keycloak. Der Wechsel auf einen zentralen IdP erfolgt rein über Konfiguration: Issuer, JWKS und Client-ID sind Umgebungsvariablen, die Frontend-Konfiguration wird beim Containerstart geschrieben.
3. **Konten (E-28):**
   - Es gibt keine automatische Kontoanlage. Administrative Benutzer werden vorab über den Benutzernamen erfasst.
   - Beim ersten Login wird das Konto an (`issuer`, `sub`) gebunden. Diese Bindung ist unveränderlich.
   - Meldet sich eine andere Identität mit demselben Benutzernamen an, wird sie abgewiesen.
4. **Autorisierung:**
   - Ein Recht ergibt sich aus Recht (Katalog im Code) × Geltungsbereich × Vererbung × Gültigkeit.
   - Geprüft wird zentral im `AuthorizationService`, mit Default-Deny.
   - Ein Aspekt blockiert jede Controller-Antwort ohne vorangegangene Prüfung (HTTP 500, kein Inhalt).
   - Verweigerungen sind einheitlich (`403 Zugriff verweigert`), unabhängig davon, ob das Objekt existiert.
5. **Unvereinbarkeiten:**
   - SoD-1, SoD-2 und SoD-5 werden bei jeder Zuweisung und Rollenänderung geprüft. SoD-5 ist per Mandanteinstellung aktiv (E-05).
   - SoD-3 umfasst drei Regeln: keine Selbstzuweisung, keine Rechteausweitung, keine Änderung selbst gehaltener Rollen.
   - Ein Bericht zeigt Unvereinbarkeiten, die nachträglich entstanden sind, etwa durch Strukturänderungen oder eine deaktivierte Einstellung.
6. **Bootstrap:** Solange niemand die Rolle `ORG_ADMIN` hält, erhält der konfigurierte Benutzer mandantenweit `ORG_ADMIN` und `AUDITOR`.

> **Nachtrag (Review Inkrement 1):** Die Erstbindung (Ziff. 3) wurde abgesichert (aktiv, Bindungsfrist,
> verifizierte E-Mail, atomare Bindung), und die Grenzen des Aspekts (Ziff. 4) sind in
> [ADR-0008](0008-kontosichtbarkeit-kontobindung-pruefabdeckung.md) dokumentiert.

> **Nachtrag (Zwischenreview, PO-Entscheid E-28):** Die Erstbindung über den Benutzernamen (Ziff. 3) ist **nur
> in der Entwicklungsumgebung** zulässig. Produktive administrative Konten werden vorab über (`issuer`, `sub`)
> zugeordnet (bevorzugt) oder über eine vorab erfasste, vom vertrauenswürdigen IdP verifizierte E-Mail.
> Atomare Bindung, Frist und Statusprüfung bleiben. **Umgesetzt** (N-5, US-314); ein kontrolliertes
> Verfahren zur Wiederherstellung/Änderung der Bindung ist im Backlog (US-313). Details: ADR-0008 §2a; Sperrkonzept
> und Stichtagsprüfung: ADR-0009.

## Alternativen

- **Backend-for-Frontend** (Session-Cookie, Token nur serverseitig): höherer Schutz gegen Token-Diebstahl per XSS, aber mehr Komplexität (CSRF, Sessions). Vor der Produktivsetzung neu zu bewerten (offener Punkt).
- **Rollen im IdP:** verworfen, weil die Rechte an Organisationseinheiten gebunden sind und historisiert werden müssen.

## Konsequenzen und Einschränkungen

- MFA wird im **Entwicklungs-Realm nicht erzwungen** (R-15). Für den Produktivbetrieb ist MFA im IdP zu erzwingen (Dok. 02 §6).
- Der Aspekt prüft erst nach der Ausführung des Endpunkts. Schreibende Endpunkte prüfen deshalb vor der Transaktion; so ist es auch umgesetzt. Der Aspekt ist ein Sicherheitsnetz.
