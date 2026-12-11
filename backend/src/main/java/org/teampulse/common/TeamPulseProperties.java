package org.teampulse.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;
import java.util.UUID;

/**
 * Technische Konfiguration. Organisationsspezifische Inhalte gehören nicht hierher,
 * sondern in die Mandantenkonfiguration bzw. Daten (ARC-01).
 *
 * @param environment {@code development} oder {@code production} (Standard). Steuert u. a. die zulässigen
 *                    Bindungsmodi (E-28).
 */
@ConfigurationProperties(prefix = "teampulse")
public record TeamPulseProperties(
        UUID tenantId,
        String environment,
        Security security,
        Bootstrap bootstrap,
        DevSeed devSeed) {

    public boolean isDevelopment() {
        return "development".equalsIgnoreCase(environment);
    }

    /** Bindungsmodi für die Erstbindung administrativer Konten (E-28, US-314). */
    public enum BindingMode { SUBJECT, VERIFIED_EMAIL, USERNAME_DEV }

    /**
     * @param linkValidityDays    Frist (Tage) für die Erstbindung vorab erfasster Konten
     * @param bindingMode         Standard SUBJECT
     * @param trustedIssuers      Aussteller, deren verifizierte E-Mail für VERIFIED_EMAIL anerkannt wird
     *                            (leer = nur der konfigurierte Aussteller)
     * @param lookupLimitPerHour  Abfragebegrenzung der exakten Benutzersuche je Person (N-7)
     */
    public record Security(String issuer, String jwkSetUri, String audience, Integer linkValidityDays,
                           BindingMode bindingMode, List<String> trustedIssuers, Integer lookupLimitPerHour) {
        public int linkValidityDaysOrDefault() {
            return linkValidityDays == null || linkValidityDays < 1 ? 14 : linkValidityDays;
        }

        public BindingMode bindingModeOrDefault() {
            return bindingMode == null ? BindingMode.SUBJECT : bindingMode;
        }

        public List<String> trustedIssuersOrDefault() {
            return trustedIssuers == null || trustedIssuers.isEmpty() || trustedIssuers.stream().allMatch(String::isBlank)
                    ? List.of(issuer) : trustedIssuers.stream().filter(s -> !s.isBlank()).toList();
        }

        public int lookupLimitPerHourOrDefault() {
            return lookupLimitPerHour == null || lookupLimitPerHour < 1 ? 30 : lookupLimitPerHour;
        }
    }

    /**
     * Erste Administration (nur wenn die Bootstrap-Rollen noch niemand hält). Im Modus SUBJECT sind
     * {@code adminIssuer}/{@code adminSubject}, im Modus VERIFIED_EMAIL ist {@code adminEmail} erforderlich.
     */
    public record Bootstrap(String adminUsername, String adminDisplayName, String adminIssuer, String adminSubject,
                            String adminEmail) {
    }

    /** Synthetische Testdaten (nur Entwicklung/Test). Leer = deaktiviert. */
    public record DevSeed(String file) {
    }
}
