package org.teampulse.web;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.teampulse.iam.AuthorizationTracker;

/**
 * Default-Deny auf Ebene der Web-Schicht (IAM-05): Jede Controller-Methode unter /api muss eine
 * Berechtigungsprüfung des AuthorizationService durchlaufen. Fehlt sie, wird die Antwort verweigert
 * (HTTP 500 + Log), statt ungeprüfte Daten auszuliefern. Ausnahmen: {@link PublicEndpoint}.
 *
 * <p><b>Grenzen (B-003, ADR-0008):</b> Der Aspekt stellt nur fest, DASS eine Prüfung stattfand – nicht, ob sie den
 * tatsächlich angeforderten Bereich abdeckt. Er greift erst nach der Ausführung (schreibende Dienste prüfen deshalb
 * vor jeder Änderung) und nur für Klassen, die direkt mit @RestController/@Controller annotiert sind (Architekturtest
 * erzwingt das; EndpointCoverageIT prüft alle registrierten Endpunkte zur Laufzeit).
 */
@Aspect
@Component
public class AuthorizationEnforcementAspect {

    private static final Logger LOG = LoggerFactory.getLogger(AuthorizationEnforcementAspect.class);

    @Around("(within(@org.springframework.web.bind.annotation.RestController *) "
            + "|| within(@org.springframework.stereotype.Controller *)) "
            + "&& execution(public * *(..)) "
            + "&& !@annotation(org.teampulse.web.PublicEndpoint)")
    public Object enforce(ProceedingJoinPoint pjp) throws Throwable {
        AuthorizationTracker.reset();
        try {
            Object result = pjp.proceed();
            if (!AuthorizationTracker.wasChecked()) {
                LOG.error("Endpunkt ohne Berechtigungsprüfung blockiert: {}", pjp.getSignature().toShortString());
                throw new MissingAuthorizationCheckException(pjp.getSignature().toShortString());
            }
            return result;
        } finally {
            AuthorizationTracker.clear();
        }
    }

    public static class MissingAuthorizationCheckException extends RuntimeException {
        public MissingAuthorizationCheckException(String endpoint) {
            super("Fehlende Berechtigungsprüfung: " + endpoint);
        }
    }
}
