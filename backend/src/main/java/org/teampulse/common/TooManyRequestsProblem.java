package org.teampulse.common;

/** Abfragebegrenzung überschritten (HTTP 429). */
public class TooManyRequestsProblem extends RuntimeException {
    public TooManyRequestsProblem() {
        super("Zu viele Anfragen – bitte später erneut versuchen.");
    }
}
