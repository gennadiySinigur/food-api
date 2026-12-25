package com.gennadiysinigur.foodapi.security;

import com.gennadiysinigur.foodapi.web.Problem;
import com.gennadiysinigur.foodapi.web.ProblemWriter;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Answers a request without a valid token. Spring sets the status and
 * {@code WWW-Authenticate}, which says what is wrong with the token; the body
 * is the same {@link Problem} as for any other error.
 */
@Component
class LoginNeeded implements AuthenticationEntryPoint {
    private final AuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
    private final ProblemWriter problems;

    LoginNeeded(ProblemWriter problems) {
        this.problems = problems;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response, AuthenticationException ex)
            throws IOException, ServletException {
        bearer.commence(request, response, ex);
        problems.write(response, Problem.of(
                HttpStatus.valueOf(response.getStatus()), "The request needs a valid access token."));
    }
}
