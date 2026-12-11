package io.github.ansonrock777.ledger.common;

import java.util.List;
import org.springframework.http.HttpStatus;

/**
 * An expected failure with a client-safe message, turned into an RFC 9457 ProblemDetail reply by
 * {@link ApiExceptionHandler}. Messages here are shown to the caller, so they never contain SQL,
 * stack traces or other internal detail.
 */
public class ApiProblem extends RuntimeException {

    private final HttpStatus status;
    private final String title;
    private final List<String> errors;

    public ApiProblem(HttpStatus status, String title, String detail) {
        this(status, title, detail, List.of());
    }

    /** With a list of client-safe problems (e.g. one per bad CSV line), sent as "errors". */
    public ApiProblem(HttpStatus status, String title, String detail, List<String> errors) {
        super(detail);
        this.status = status;
        this.title = title;
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public static ApiProblem badRequest(String detail) {
        return new ApiProblem(HttpStatus.BAD_REQUEST, "Invalid request", detail);
    }

    public static ApiProblem forbidden(String detail) {
        return new ApiProblem(HttpStatus.FORBIDDEN, "Forbidden", detail);
    }

    public static ApiProblem notFound(String detail) {
        return new ApiProblem(HttpStatus.NOT_FOUND, "Not found", detail);
    }

    public static ApiProblem conflict(String detail) {
        return new ApiProblem(HttpStatus.CONFLICT, "Conflict", detail);
    }

    public static ApiProblem unprocessable(String title, String detail) {
        return new ApiProblem(HttpStatus.UNPROCESSABLE_CONTENT, title, detail);
    }
}
