package com.gennadiysinigur.foodapi.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.LinkedHashMap;
import java.util.Map;

/** Errors as RFC 7807 problem details; validation errors have one message per field. */
@RestControllerAdvice
public class ApiErrors {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail invalid(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FieldError error : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(error.getField(), error.getDefaultMessage());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "The recipe is not valid.");
        problem.setProperty("errors", errors);
        return problem;
    }

    /** The client needs the stored recipe to let the user choose, so it comes along as {@code current}. */
    @ExceptionHandler(RecipeChangedException.class)
    public ProblemDetail changed(RecipeChangedException ex) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT, "The recipe has changed since the version this edit was made from.");
        problem.setProperty("current", ex.getCurrent());
        return problem;
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail unreadable(HttpMessageNotReadableException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "The request body could not be read.");
    }

    /** A malformed id cannot match any recipe. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ProblemDetail badId(MethodArgumentTypeMismatchException ex) {
        return ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
    }
}
