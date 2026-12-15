package io.github.ansonrock777.ledger.common;

import jakarta.servlet.http.HttpServletRequest;
import java.sql.SQLException;
import java.sql.SQLTransientConnectionException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import tools.jackson.core.JacksonException;
import tools.jackson.core.exc.StreamConstraintsException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/**
 * Every error becomes an RFC 9457 ProblemDetail. Replies never contain stack traces, exception
 * messages from libraries, or SQL: unexpected errors are logged in full on the server and the
 * caller only sees a generic 500.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /**
     * Postgres cancelled the statement and rolled the transaction back: lock_timeout (55P03),
     * statement_timeout (57014), deadlock (40P01), serialization failure (40001).
     */
    private static final Set<String> ROLLED_BACK_TRY_AGAIN = Set.of("55P03", "57014", "40P01", "40001");

    @ExceptionHandler(ApiProblem.class)
    ResponseEntity<ProblemDetail> handleApiProblem(ApiProblem problem) {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(problem.status(), problem.getMessage());
        body.setTitle(problem.title());
        if (!problem.errors().isEmpty()) {
            body.setProperty("errors", problem.errors());
        }
        return ResponseEntity.status(problem.status()).body(body);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception e, HttpServletRequest request) {
        if (isBusy(e)) {
            log.warn("Busy: {} {} was rolled back", request.getMethod(), request.getRequestURI(), e);
            ProblemDetail busy = ProblemDetail.forStatusAndDetail(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The ledger is busy and nothing was saved. Try again (with the same Idempotency-Key, if you sent one).");
            busy.setTitle("Busy");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, "1")
                    .body(busy);
        }
        log.error(
                "Unexpected error on {} {} (Idempotency-Key={})",
                request.getMethod(),
                request.getRequestURI(),
                request.getHeader("Idempotency-Key"),
                e);
        // A COMMIT can fail after the database saved the data (e.g. the connection drops), so the
        // reply must not promise "nothing changed". The idempotency key makes a retry safe.
        ProblemDetail body = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "Something went wrong on our side. The request may not have been saved; "
                        + "retry with the same Idempotency-Key.");
        body.setTitle("Internal error");
        return ResponseEntity.internalServerError().body(body);
    }

    private static boolean isBusy(Exception e) {
        // The whole chain, not only the root: Hikari may add its last connection failure as the cause.
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof SQLTransientConnectionException // no connection from the pool
                    || (t instanceof SQLException sql && ROLLED_BACK_TRY_AGAIN.contains(sql.getSQLState()))) {
                return true;
            }
        }
        return false;
    }

    /** Bean-validation errors: list each field and its message (both come from our own annotations). */
    @Override
    protected @Nullable ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = ex.getBindingResult().getFieldErrors().stream()
                .collect(Collectors.toMap(
                        fe -> fe.getField(),
                        fe -> String.valueOf(fe.getDefaultMessage()),
                        (a, b) -> a + "; " + b,
                        java.util.TreeMap::new));
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Some fields are invalid.");
        body.setTitle("Invalid request");
        body.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(body);
    }

    /** Unreadable JSON: say which field is wrong, but never echo parser internals. */
    @Override
    protected @Nullable ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        String detail = "The request body is not valid JSON for this endpoint.";
        Throwable cause = ex.getMostSpecificCause();
        if (cause instanceof UnrecognizedPropertyException unknown) {
            detail = "Unknown field '%s' is not allowed.".formatted(unknown.getPropertyName());
        } else if (cause instanceof StreamConstraintsException) {
            detail = "The request body is too large or too deeply nested.";
        } else if (cause instanceof JacksonException jx && !jx.getPath().isEmpty()) {
            detail = "Field '%s' has the wrong type (amounts are whole paise, as an integer)."
                    .formatted(fieldPath(jx.getPath()));
        }
        ProblemDetail body = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        body.setTitle("Invalid request");
        return ResponseEntity.badRequest().body(body);
    }

    private static String fieldPath(List<JacksonException.Reference> path) {
        return path.stream()
                .map(r -> r.getPropertyName() != null ? r.getPropertyName() : "[" + r.getIndex() + "]")
                .collect(Collectors.joining("."));
    }
}
