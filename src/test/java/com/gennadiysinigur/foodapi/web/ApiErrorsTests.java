package com.gennadiysinigur.foodapi.web;

import com.gennadiysinigur.foodapi.TestDatabase;
import com.gennadiysinigur.foodapi.openapi.DescribedAnswers;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

/**
 * Every error has the same format, whoever answers it: a controller, Spring
 * MVC, the token check or Tomcat's error page. MockMvc doesn't have the last
 * one, so these tests talk to a real server.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ImportTestcontainers(TestDatabase.class)
class ApiErrorsTests {
    private static final String RECIPE = """
            {"title": "Omelette", "ingredients": [{"name": "Eggs"}], "steps": ["Whisk."], "version": 0}
            """;

    private final HttpClient http = HttpClient.newHttpClient();

    @Value("${local.server.port}")
    private int port;

    /** Stands in for Auth0: the tokens are just names. */
    @MockitoBean
    private JwtDecoder tokens;

    @BeforeEach
    void tokens() {
        when(tokens.decode("ana")).thenReturn(token("auth0|ana"));
        when(tokens.decode("expired")).thenThrow(new BadJwtException("Jwt expired"));
        when(tokens.decode("auth0-is-down")).thenThrow(new JwtException("Couldn't retrieve the keys"));
        // Too long for its column, so saving a recipe fails with an exception that nobody expects.
        when(tokens.decode("breaks-the-database")).thenReturn(token("x".repeat(200)));
    }

    @Test
    void noToken() throws Exception {
        HttpResponse<String> answer = send(request("/api/v1/my-recipes"));

        assertProblem(answer, 401, "unauthorized");
        assertThat(answer.headers().firstValue("WWW-Authenticate")).get().asString().startsWith("Bearer");
    }

    @Test
    void expiredToken() throws Exception {
        HttpResponse<String> answer = send(request("/api/v1/my-recipes", "expired"));

        assertProblem(answer, 401, "unauthorized");
        assertThat(answer.headers().firstValue("WWW-Authenticate")).get().asString()
                .contains("error=\"invalid_token\"");
    }

    @Test
    void unknownRecipe() throws Exception {
        String path = "/api/v1/my-recipes/" + UUID.randomUUID();

        assertProblem(send(request(path, "ana")), 404, "recipe_not_found");
        assertProblem(send(json(path).PUT(BodyPublishers.ofString(RECIPE))), 404, "recipe_not_found");
        assertProblem(send(request(path, "ana").DELETE()), 404, "recipe_not_found");
        assertProblem(send(request("/api/v1/my-recipes/not-a-uuid", "ana")), 404, "recipe_not_found");
    }

    /** Not the same as an unknown recipe: a client must not take a wrong address for a deleted recipe. */
    @Test
    void unknownPath() throws Exception {
        assertProblem(send(request("/api/nothing-here", "ana")), 404, "not_found");
        assertProblem(send(request("/nothing-here")), 404, "not_found");
        assertProblem(send(request("/error")), 404, "not_found");
    }

    /**
     * A tab with the code from before /api/v1 may still ask for these. It must not hear
     * recipe_not_found: it would tell the user that the recipe is deleted.
     */
    @Test
    void addressesFromBeforeV1() throws Exception {
        String old = "/api/my-recipes";
        String recipe = old + "/" + UUID.randomUUID();

        for (String path : List.of(old, recipe)) {
            assertProblem(send(request(path)), 401, "unauthorized");
            assertProblem(send(request(path, "ana")), 404, "not_found");
        }
        for (String path : List.of(old, old + "/add")) {
            assertProblem(send(json(path).POST(BodyPublishers.ofString(RECIPE))), 404, "not_found");
        }
        for (String path : List.of(recipe, recipe + "/update")) {
            assertProblem(send(json(path).PUT(BodyPublishers.ofString(RECIPE))), 404, "not_found");
        }
        for (String path : List.of(recipe, recipe + "/delete")) {
            assertProblem(send(request(path, "ana").DELETE()), 404, "not_found");
        }
    }

    @Test
    void wrongMethod() throws Exception {
        HttpResponse<String> answer = send(request("/api/v1/my-recipes", "ana").DELETE());

        assertProblem(answer, 405, "method_not_allowed");
        assertThat(answer.headers().firstValue("Allow")).get().asString().contains("GET", "POST");
    }

    @Test
    void wrongContentType() throws Exception {
        assertProblem(send(request("/api/v1/my-recipes", "ana")
                .header("Content-Type", "text/plain").POST(BodyPublishers.ofString(RECIPE))),
                415, "unsupported_media_type");
    }

    @Test
    void wrongAccept() throws Exception {
        assertProblem(send(request("/api/v1/my-recipes", "ana").header("Accept", "image/png")), 406, "not_acceptable");
    }

    @Test
    void unreadableBody() throws Exception {
        assertProblem(send(json("/api/v1/my-recipes").POST(BodyPublishers.ofString("{\"title\": "))),
                400, "body_unreadable");
    }

    @Test
    void malformedIdempotencyKey() throws Exception {
        assertProblem(send(json("/api/v1/my-recipes").header("Idempotency-Key", "oops")
                .POST(BodyPublishers.ofString(RECIPE))), 400, "idempotency_key_invalid");
    }

    @Test
    void addressRefusedByTheFirewall() throws Exception {
        assertProblem(send(request("/api/v1/my-recipes;a=1", "ana")), 400, "bad_request");
    }

    @Test
    void failureInAController() throws Exception {
        HttpResponse<String> answer = send(HttpRequest.newBuilder(uri("/api/v1/my-recipes"))
                .header("Authorization", "Bearer breaks-the-database")
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(RECIPE)));

        assertProblem(answer, 500, "internal_server_error");
        assertThat(answer.body()).doesNotContain("SQL", "owner_id", "Exception");
    }

    /** The token can't be checked, which doesn't mean that the user has to log in again. */
    @Test
    void failureInTheTokenCheck() throws Exception {
        HttpResponse<String> answer = send(request("/api/v1/my-recipes", "auth0-is-down"));

        assertProblem(answer, 500, "internal_server_error");
        assertThat(answer.body()).doesNotContain("keys");
    }

    private static void assertProblem(HttpResponse<String> answer, int status, String code) {
        assertThat(answer.statusCode()).as(answer.body()).isEqualTo(status);
        assertThat(answer.headers().firstValue("Content-Type")).get().asString()
                .startsWith("application/problem+json");
        assertThat(JsonPath.<Integer>read(answer.body(), "$.status")).isEqualTo(status);
        assertThat(JsonPath.<String>read(answer.body(), "$.code")).isEqualTo(code);
        assertThat(JsonPath.<String>read(answer.body(), "$.title")).isNotBlank();
        assertThat(JsonPath.<String>read(answer.body(), "$.detail")).isNotBlank();
    }

    private HttpRequest.Builder json(String path) {
        return request(path, "ana").header("Content-Type", "application/json");
    }

    private HttpRequest.Builder request(String path, String token) {
        return request(path).header("Authorization", "Bearer " + token);
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(uri(path));
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        HttpResponse<String> answer = http.send(request.build(), BodyHandlers.ofString());
        DescribedAnswers.assertDescribed(
                answer.request().method(), answer.request().uri().getPath(), answer.statusCode(),
                name -> answer.headers().firstValue(name).orElse(null), answer.body());
        return answer;
    }

    private static Jwt token(String subject) {
        return Jwt.withTokenValue("token").header("alg", "none").subject(subject).build();
    }
}
