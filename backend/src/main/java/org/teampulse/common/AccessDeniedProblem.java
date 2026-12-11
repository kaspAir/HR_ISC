package org.teampulse.common;

/**
 * Verweigerter Zugriff. Bewusst ohne Angabe, ob das Zielobjekt existiert (keine Enumeration).
 */
public class AccessDeniedProblem extends RuntimeException {
    public AccessDeniedProblem() {
        super("Zugriff verweigert");
    }
}
