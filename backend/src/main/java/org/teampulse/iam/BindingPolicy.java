package org.teampulse.iam;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.teampulse.common.TeamPulseProperties;
import org.teampulse.common.TeamPulseProperties.BindingMode;

import java.util.ArrayList;
import java.util.List;

/**
 * E-28 / US-314: Prüft die Konfiguration der Erstbindung beim Start und verweigert den Start bei unzulässiger
 * Konfiguration (fail closed):
 * <ul>
 *   <li>{@code USERNAME_DEV} nur mit {@code teampulse.environment=development}.</li>
 *   <li>Synthetische Testdaten nur in der Entwicklungsumgebung.</li>
 *   <li>Eine konfigurierte Bootstrap-Administration muss im gewählten Modus bindbar sein.</li>
 * </ul>
 */
@Component
public class BindingPolicy {

    private static final Logger LOG = LoggerFactory.getLogger(BindingPolicy.class);

    private final BindingMode mode;
    private final List<String> trustedIssuers;

    public BindingPolicy(TeamPulseProperties props) {
        List<String> errors = validate(props);
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Unzulässige Sicherheitskonfiguration – Start verweigert: " + errors);
        }
        this.mode = props.security().bindingModeOrDefault();
        this.trustedIssuers = props.security().trustedIssuersOrDefault();
        LOG.info("Bindungsmodus {} (Umgebung {})", mode, props.isDevelopment() ? "development" : "production");
    }

    public static List<String> validate(TeamPulseProperties props) {
        List<String> errors = new ArrayList<>();
        var sec = props.security();
        BindingMode mode = sec == null ? BindingMode.SUBJECT : sec.bindingModeOrDefault();
        if (mode == BindingMode.USERNAME_DEV && !props.isDevelopment()) {
            errors.add("Bindungsmodus USERNAME_DEV ist nur mit teampulse.environment=development zulässig");
        }
        if (props.devSeed() != null && props.devSeed().file() != null && !props.devSeed().file().isBlank()
                && !props.isDevelopment()) {
            errors.add("Synthetische Testdaten (teampulse.dev-seed.file) nur in der Entwicklungsumgebung");
        }
        var b = props.bootstrap();
        if (b != null && b.adminUsername() != null && !b.adminUsername().isBlank()) {
            if (mode == BindingMode.SUBJECT && (isBlank(b.adminIssuer()) || isBlank(b.adminSubject()))) {
                errors.add("Bootstrap-Administration im Modus SUBJECT benötigt admin-issuer und admin-subject");
            }
            if (mode == BindingMode.VERIFIED_EMAIL && isBlank(b.adminEmail())) {
                errors.add("Bootstrap-Administration im Modus VERIFIED_EMAIL benötigt admin-email");
            }
        }
        return errors;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    public BindingMode mode() {
        return mode;
    }

    public boolean isTrustedIssuer(String issuer) {
        return trustedIssuers.contains(issuer);
    }
}
