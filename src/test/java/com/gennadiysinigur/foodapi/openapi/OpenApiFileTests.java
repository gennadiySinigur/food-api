package com.gennadiysinigur.foodapi.openapi;

import com.gennadiysinigur.foodapi.TestDatabase;
import com.gennadiysinigur.foodapi.controllers.MyRecipesController;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import com.jayway.jsonpath.JsonPath;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.metadata.ElementDescriptor;
import jakarta.validation.metadata.PropertyDescriptor;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Keeps openapi.yaml equal to the code. springdoc reads the paths, types and
 * limits from the controllers and records; openapi-notes.yaml adds what they
 * can't tell, such as the errors and the meaning of a field.
 */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@ImportTestcontainers(TestDatabase.class)
@AutoConfigureMockMvc
class OpenApiFileTests {
    static final Path FILE = Path.of("openapi.yaml");
    private static final Path NOTES = Path.of("src/test/resources/openapi-notes.yaml");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private Validator validator;

    @Test
    void openApiFileIsWhatTheCodeSays() throws Exception {
        Map<String, Object> description = fromCode();
        OpenApiNotes.add(new Yaml().load(Files.readString(NOTES)), description);
        String expected = asYaml(description);

        if (!expected.equals(Files.readString(FILE))) {
            Files.writeString(FILE, expected);
            fail("openapi.yaml did not match the code and has been rewritten from it. "
                    + "Look at the change: if the API was meant to change so, commit the file.");
        }
    }

    private Map<String, Object> fromCode() throws Exception {
        String json = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        Map<String, Object> description = JsonPath.read(json, "$");
        // A made-up title and the address of the test.
        description.remove("info");
        description.remove("servers");

        Object key = ReflectionTestUtils.getField(MyRecipesController.class, "KEY");
        map(description, "paths").values().forEach(path -> asMap(path).values().stream()
                .map(OpenApiFileTests::asMap)
                .forEach(operation -> {
                    // springdoc numbers the ids when a method has two paths; the notes give better ones.
                    operation.remove("operationId");
                    for (Object parameter : (List<?>) operation.getOrDefault("parameters", List.of())) {
                        if (asMap(parameter).get("name").equals("Idempotency-Key")) {
                            map(asMap(parameter), "schema").put("pattern", "^" + key + "$");
                        }
                    }
                }));

        Map<String, Object> schemas = map(description, "components", "schemas");
        for (Class<?> body : List.of(RecipeRequest.class, RecipeRequest.IngredientDto.class)) {
            Map<String, Object> fields = map(schemas, body.getSimpleName(), "properties");
            for (PropertyDescriptor field : validator.getConstraintsForClass(body).getConstrainedProperties()) {
                Map<String, Object> schema = asMap(fields.get(field.getPropertyName()));
                addConstraints(field, schema);
                field.getConstrainedContainerElementTypes()
                        .forEach(element -> addConstraints(element, map(schema, "items")));
            }
        }
        return description;
    }

    /** What springdoc leaves out or gets wrong: it takes the smallest size from @Size alone, and ignores flags. */
    private static void addConstraints(ElementDescriptor element, Map<String, Object> schema) {
        element.getConstraintDescriptors().forEach(constraint -> {
            switch (constraint.getAnnotation()) {
                case NotBlank _ -> {
                    schema.put("minLength", 1);
                    schema.put("pattern", "\\S");
                }
                case NotEmpty _ -> schema.put("minItems", 1);
                case Pattern pattern when List.of(pattern.flags()).contains(Pattern.Flag.CASE_INSENSITIVE) ->
                        // OpenAPI has no flags: "http" becomes "[hH][tT][tT][pP]", and "\S" stays.
                        schema.put("pattern", java.util.regex.Pattern.compile("(?<!\\\\)[a-z]")
                                .matcher(pattern.regexp())
                                .replaceAll(letter -> "[" + letter.group() + letter.group().toUpperCase() + "]"));
                default -> {
                }
            }
        });
    }

    private static String asYaml(Map<String, Object> description) {
        DumperOptions options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setIndicatorIndent(2);
        options.setIndentWithIndicator(true);
        options.setSplitLines(false);
        return new Yaml(options).dump(sorted(description));
    }

    /** The JVM promises no order of the methods in a class, so the keys get one. */
    private static Object sorted(Object value) {
        return switch (value) {
            case Map<?, ?> map -> {
                Map<Object, Object> sorted = new TreeMap<>();
                map.forEach((key, field) -> sorted.put(key, sorted(field)));
                yield sorted;
            }
            case List<?> list -> list.stream().map(OpenApiFileTests::sorted).toList();
            case null, default -> value;
        };
    }

    private static Map<String, Object> map(Map<String, Object> from, String... keys) {
        for (String key : keys) {
            from = asMap(from.get(key));
        }
        return from;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return (Map<String, Object>) value;
    }
}
