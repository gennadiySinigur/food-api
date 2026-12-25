package com.gennadiysinigur.foodapi.web;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;

import java.util.Locale;

/**
 * The one format of all errors: RFC 9457 problem details with a {@code code}.
 *
 * A client decides by {@code code}. {@code detail} is for developers and always
 * in English: what the user reads is up to the client.
 */
public final class Problem {
    static final String CODE = "code";

    private Problem() {
    }

    public static ProblemDetail of(HttpStatus status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty(CODE, code);
        return problem;
    }

    /** For an error that its status says all about, e.g. {@code method_not_allowed}. */
    public static ProblemDetail of(HttpStatus status, String detail) {
        return of(status, codeOf(status), detail);
    }

    static String codeOf(HttpStatus status) {
        return status.name().toLowerCase(Locale.ROOT);
    }
}
