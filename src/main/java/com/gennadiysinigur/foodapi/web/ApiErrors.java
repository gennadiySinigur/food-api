package com.gennadiysinigur.foodapi.web;

import org.springframework.beans.TypeMismatchException;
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

import java.util.List;
import java.util.Map;

/**
 * Turns exceptions into a {@link Problem}. The parent class knows Spring's own
 * ones, such as an unknown path or a wrong method; they get the code of their
 * status. {@link ErrorPage} answers the rest.
 */
@RestControllerAdvice
public class ApiErrors extends ResponseEntityExceptionHandler {
    @ExceptionHandler(RecipeNotFoundException.class)
    public ProblemDetail notFound() {
        return recipeNotFound();
    }

    /** The client needs the stored recipe to let the user choose, so it comes along as {@code current}. */
    @ExceptionHandler(RecipeChangedException.class)
    public ProblemDetail changed(RecipeChangedException ex) {
        ProblemDetail problem = Problem.of(HttpStatus.CONFLICT, "recipe_changed",
                "The recipe has changed since the version this edit was made from.");
        problem.setProperty("current", ex.getCurrent());
        return problem;
    }

    @ExceptionHandler(IdempotencyKeyInvalidException.class)
    public ProblemDetail idempotencyKeyInvalid() {
        return Problem.of(HttpStatus.BAD_REQUEST, "idempotency_key_invalid",
                "The Idempotency-Key must be 8 to 64 Latin letters, digits and hyphens.");
    }

    @ExceptionHandler(VersionRequiredException.class)
    public ProblemDetail versionRequired() {
        return Problem.of(HttpStatus.BAD_REQUEST, "version_required",
                "Send the version of the recipe that the change was made from, 0 for a new recipe.");
    }

    @ExceptionHandler(CursorInvalidException.class)
    public ProblemDetail cursorInvalid() {
        return Problem.of(HttpStatus.BAD_REQUEST, "cursor_invalid",
                "The cursor must be the nextCursor of an earlier answer.");
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Violation> violations = ex.getBindingResult().getFieldErrors().stream()
                .map(Violation::of)
                .distinct()
                .toList();
        ProblemDetail problem = Problem.of(HttpStatus.BAD_REQUEST, "recipe_invalid", "The recipe is not valid.");
        problem.setProperty("violations", violations);
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = Problem.of(
                HttpStatus.BAD_REQUEST, "body_unreadable", "The request body could not be read.");
        return handleExceptionInternal(ex, problem, headers, HttpStatus.BAD_REQUEST, request);
    }

    /** The only typed parameter is a recipe's id, and a malformed one cannot match any recipe. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return handleExceptionInternal(ex, recipeNotFound(), headers, HttpStatus.NOT_FOUND, request);
    }

    @Override
    protected ResponseEntity<Object> createResponseEntity(
            Object body, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (body instanceof ProblemDetail problem && !hasCode(problem)) {
            HttpStatus known = HttpStatus.resolve(status.value());
            problem.setProperty(Problem.CODE,
                    Problem.codeOf(known == null ? HttpStatus.INTERNAL_SERVER_ERROR : known));
        }
        return super.createResponseEntity(body, headers, status, request);
    }

    private static ProblemDetail recipeNotFound() {
        return Problem.of(HttpStatus.NOT_FOUND, "recipe_not_found", "There is no such recipe.");
    }

    private static boolean hasCode(ProblemDetail problem) {
        Map<String, Object> properties = problem.getProperties();
        return properties != null && properties.containsKey(Problem.CODE);
    }
}
