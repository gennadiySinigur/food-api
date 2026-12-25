package com.gennadiysinigur.foodapi.openapi;

import com.jayway.jsonpath.JsonPath;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.setup.ConfigurableMockMvcBuilder;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Compares the answers in tests with openapi.yaml. The errors there are
 * written by hand, and this notices when the API answers something else.
 *
 * A test class with MockMvc imports it, and then every answer is checked.
 */
@TestConfiguration
public class DescribedAnswers implements MockMvcBuilderCustomizer {
    private static final Map<String, Object> API = read();

    @Override
    public void customize(ConfigurableMockMvcBuilder<?> builder) {
        builder.alwaysExpect(result -> {
            MockHttpServletResponse answer = result.getResponse();
            assertDescribed(result.getRequest().getMethod(), result.getRequest().getRequestURI(),
                    answer.getStatus(), answer::getHeader, answer.getContentAsString());
        });
    }

    /** A request that no operation in the file matches, such as one to an unknown path, is not checked. */
    public static void assertDescribed(
            String method, String path, int status, Function<String, String> header, String body) {
        Map<String, Object> operation = operation(method, path);
        if (operation == null) {
            return;
        }
        String answer = "%s %s: %d %s".formatted(method, path, status, body);
        Map<String, Object> responses = map(operation, "responses");
        boolean other = !responses.containsKey(String.valueOf(status));
        Map<String, Object> response = resolved(responses.get(other ? "default" : String.valueOf(status)));

        map(response, "headers").keySet().forEach(name ->
                assertThat(header.apply(name)).as(name + " of " + answer).isNotNull());

        Map<String, Object> content = map(response, "content");
        if (content.isEmpty()) {
            assertThat(body).as(answer).isEmpty();
            return;
        }
        String type = String.valueOf(header.apply("Content-Type")).split(";")[0];
        assertThat(content).as("content of " + answer).containsKey(type);
        Map<String, Object> described = map(content, type);
        Object value = JsonPath.read(body, "$");
        assertMatches(map(described, "schema"), value, answer);
        if (type.equals(MediaType.APPLICATION_PROBLEM_JSON_VALUE) && !other) {
            assertThat(map(described, "examples")).as("codes for " + answer).containsKey((String) asMap(value).get("code"));
        }
    }

    /** Fields, their types, and which of them are always there. Not the limits, which are for requests. */
    private static void assertMatches(Map<String, Object> reference, Object value, String place) {
        Map<String, Object> schema = resolved(reference);
        Object described = schema.get("type");
        String type = typeOf(value);
        assertThat(type.equals(described) || described instanceof List<?> types && types.contains(type))
                .as("%s is %s, described as %s", place, type, described).isTrue();
        if (value instanceof Map<?, ?>) {
            Map<String, Object> fields = map(schema, "properties");
            assertThat(fields.keySet()).as("fields of " + place).containsAll(asMap(value).keySet());
            assertThat(asMap(value).keySet()).as("required fields of " + place)
                    .containsAll(strings(schema.getOrDefault("required", List.of())));
            asMap(value).forEach((name, field) -> assertMatches(map(fields, name), field, name + " in " + place));
        } else if (value instanceof List<?> items) {
            items.forEach(item -> assertMatches(map(schema, "items"), item, place));
        }
    }

    private static String typeOf(Object value) {
        return switch (value) {
            case null -> "null";
            case Map<?, ?> _ -> "object";
            case List<?> _ -> "array";
            case Integer _, Long _ -> "integer";
            case Number _ -> "number";
            case Boolean _ -> "boolean";
            default -> "string";
        };
    }

    /** An exact path wins over one with an {id}. */
    private static Map<String, Object> operation(String method, String path) {
        Map<String, Object> paths = map(API, "paths");
        Object found = paths.getOrDefault(path, paths.entrySet().stream()
                .filter(entry -> path.matches(entry.getKey().replaceAll("\\{\\w+}", "[^/;]+")))
                .map(Map.Entry::getValue)
                .findFirst().orElse(Map.of()));
        return asMap(asMap(found).get(method.toLowerCase()));
    }

    private static Map<String, Object> resolved(Object value) {
        Object reference = asMap(value).get("$ref");
        if (reference == null) {
            return asMap(value);
        }
        Map<String, Object> target = API;
        for (String key : reference.toString().substring("#/".length()).split("/")) {
            target = map(target, key);
        }
        return target;
    }

    private static Map<String, Object> map(Map<String, Object> from, String key) {
        return asMap(from.getOrDefault(key, Map.of()));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return (Map<String, Object>) value;
    }

    @SuppressWarnings("unchecked")
    private static List<String> strings(Object value) {
        return (List<String>) value;
    }

    private static Map<String, Object> read() {
        try {
            return new Yaml().load(Files.readString(OpenApiFileTests.FILE));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
