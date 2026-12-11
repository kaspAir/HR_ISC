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

    public record Security(String issuer, String jwkSetUri, String audience) {
    }

    /** Erster administrativer Benutzer (nur wenn noch keine Organisationsadministration existiert). */
    public record Bootstrap(String adminUsername, String adminDisplayName) {
    }

    /** Synthetische Testdaten (nur Entwicklung/Test). Leer = deaktiviert. */
    public record DevSeed(String file) {
    }
}
