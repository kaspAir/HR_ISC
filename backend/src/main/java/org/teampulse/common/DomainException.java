package org.teampulse.common;

/** Fachliche Regelverletzung (HTTP 409/400), mit stabilem Code für Client und Tests. */
public class DomainException extends RuntimeException {
    public enum Kind { CONFLICT, INVALID, NOT_FOUND }

    private final Kind kind;
    private final String code;

    public DomainException(Kind kind, String code, String message) {
        super(message);
        this.kind = kind;
        this.code = code;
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
