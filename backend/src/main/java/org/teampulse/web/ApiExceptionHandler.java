package org.teampulse.web;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.teampulse.common.AccessDeniedProblem;
import org.teampulse.common.DomainException;

/**
 * Einheitliche Fehlerantworten {code, message}. Verweigerungen sind bewusst einheitlich
 * («Zugriff verweigert»), ohne Hinweis auf Existenz des Zielobjekts.
 */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public record ApiError(String code, String message, Object details) {
        public ApiError(String code, String message) {
            this(code, message, null);
        }
    }

    @ExceptionHandler(AccessDeniedProblem.class)
    ResponseEntity<ApiError> denied(AccessDeniedProblem e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ApiError("ACCESS_DENIED", "Zugriff verweigert"));
    }

    @ExceptionHandler(org.teampulse.common.TooManyRequestsProblem.class)
    ResponseEntity<ApiError> tooMany(RuntimeException e) {
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(new ApiError("TOO_MANY_REQUESTS", e.getMessage()));
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ApiError> domain(DomainException e) {
        HttpStatus status = switch (e.kind()) {
            case CONFLICT -> HttpStatus.CONFLICT;
            case INVALID -> HttpStatus.BAD_REQUEST;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
        };
        return ResponseEntity.status(status).body(new ApiError(e.code(), e.getMessage(), e.details()));
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class,
            MethodArgumentTypeMismatchException.class})
    ResponseEntity<ApiError> invalid(Exception e) {
        return ResponseEntity.badRequest().body(new ApiError("INVALID_REQUEST", "Ungültige Anfrage."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ApiError> integrity(DataIntegrityViolationException e) {
        LOG.warn("Integritätsverletzung: {}", e.getMostSpecificCause().getMessage());
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(new ApiError("INTEGRITY_VIOLATION", "Die Änderung verletzt eine Datenbankregel."));
    }

    @ExceptionHandler(AuthorizationEnforcementAspect.MissingAuthorizationCheckException.class)
    ResponseEntity<ApiError> missingCheck(Exception e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(new ApiError("AUTHZ_CHECK_MISSING", "Interner Fehler."));
    }
}
