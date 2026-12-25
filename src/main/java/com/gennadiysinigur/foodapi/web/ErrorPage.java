package com.gennadiysinigur.foodapi.web;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * The answer to what {@link ApiErrors} doesn't see: an unexpected exception, or
 * a request that failed before it reached a controller. Tomcat logs the
 * exception and forwards here; the client only learns the status.
 *
 * Replaces Spring Boot's own error page.
 */
@RestController
public class ErrorPage implements ErrorController {
    private final ProblemWriter problems;

    public ErrorPage(ProblemWriter problems) {
        this.problems = problems;
    }

    @RequestMapping("/error")
    public void error(HttpServletRequest request, HttpServletResponse response) throws IOException {
        HttpStatus status = status(request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE));
        problems.write(response, Problem.of(status, status.getReasonPhrase()));
    }

    /** No status means that nothing failed: someone just opened /error. */
    private static HttpStatus status(Object failed) {
        HttpStatus status = failed instanceof Integer value ? HttpStatus.resolve(value) : HttpStatus.NOT_FOUND;
        return status == null ? HttpStatus.INTERNAL_SERVER_ERROR : status;
    }
}
