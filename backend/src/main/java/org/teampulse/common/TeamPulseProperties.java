package org.teampulse.common;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.UUID;

/**
 * Technische Konfiguration. Organisationsspezifische Inhalte gehören nicht hierher,
 * sondern in die Mandantenkonfiguration bzw. Daten (ARC-01).
 */
@ConfigurationProperties(prefix = "teampulse")
public record TeamPulseProperties(
        UUID tenantId,
        Security security,
        Bootstrap bootstrap,
        DevSeed devSeed) {

    /**
     * @param linkValidityDays Frist (Tage), innerhalb der ein vorab erfasstes Konto erstmals gebunden werden muss (B-002).
     */
    public record Security(String issuer, String jwkSetUri, String audience, Integer linkValidityDays) {
        public int linkValidityDaysOrDefault() {
            return linkValidityDays == null || linkValidityDays < 1 ? 14 : linkValidityDays;
        }
    }

    /** Erster administrativer Benutzer (nur wenn noch keine Organisationsadministration existiert). */
    public record Bootstrap(String adminUsername, String adminDisplayName) {
    }

    /** Synthetische Testdaten (nur Entwicklung/Test). Leer = deaktiviert. */
    public record DevSeed(String file) {
    }
}
