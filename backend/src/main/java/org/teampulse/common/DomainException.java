package org.teampulse.common;

/** Fachliche Regelverletzung (HTTP 409/400), mit stabilem Code für Client und Tests. */
public class DomainException extends RuntimeException {
    public enum Kind { CONFLICT, INVALID, NOT_FOUND }

    private final Kind kind;
    private final String code;
    private final Object details;

    public DomainException(Kind kind, String code, String message) {
        this(kind, code, message, null);
    }

    public DomainException(Kind kind, String code, String message, Object details) {
        super(message);
        this.kind = kind;
        this.code = code;
        this.details = details;
    }

    /** Konflikt mit strukturierten, bereits berechtigungsgefilterten Angaben zur Bereinigung (E-30b). */
    public static DomainException conflict(String code, String message, Object details) {
        return new DomainException(Kind.CONFLICT, code, message, details);
    }

    public Object details() {
        return details;
    }

    public static DomainException conflict(String code, String message) {
        return new DomainException(Kind.CONFLICT, code, message);
    }

    public static DomainException invalid(String code, String message) {
        return new DomainException(Kind.INVALID, code, message);
    }

    public static DomainException notFound(String what) {
        return new DomainException(Kind.NOT_FOUND, "NOT_FOUND", what + " nicht gefunden");
    }

    public Kind kind() {
        return kind;
    }

    public String code() {
        return code;
    }
}
