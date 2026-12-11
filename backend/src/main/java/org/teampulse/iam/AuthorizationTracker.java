package org.teampulse.iam;

/**
 * Merkt sich je Anfrage, ob eine Berechtigungsprüfung stattgefunden hat.
 * Die Web-Schicht verweigert Antworten von Endpunkten ohne Prüfung (Default-Deny, IAM-05).
 */
public final class AuthorizationTracker {
    private static final ThreadLocal<Boolean> CHECKED = ThreadLocal.withInitial(() -> false);

    private AuthorizationTracker() {
    }

    public static void reset() {
        CHECKED.set(false);
    }

    public static void markChecked() {
        CHECKED.set(true);
    }

    public static boolean wasChecked() {
        return CHECKED.get();
    }

    public static void clear() {
        CHECKED.remove();
    }
}
