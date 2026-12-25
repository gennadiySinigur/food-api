package com.gennadiysinigur.foodapi.openapi;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.dataformat.yaml.YAMLGenerator;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import com.gennadiysinigur.foodapi.TestDatabase;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Keeps openapi.yaml equal to the code. springdoc reads the addresses, types
 * and limits from the controllers and records; openapi-notes.yaml adds what
 * they can't tell, such as the errors and the meaning of a field.
 */
@SpringBootTest(properties = "springdoc.api-docs.enabled=true")
@ImportTestcontainers(TestDatabase.class)
@AutoConfigureMockMvc
class OpenApiFileTests {
    private static final Path FILE = Path.of("openapi.yaml");
    private static final Path NOTES = Path.of("src/test/resources/openapi-notes.yaml");

    /** The order of methods and fields in a class is up to the JVM, so the keys are sorted. */
    private static final YAMLMapper YAML = YAMLMapper.builder()
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .disable(YAMLGenerator.Feature.WRITE_DOC_START_MARKER)
            .disable(YAMLGenerator.Feature.SPLIT_LINES)
            .enable(YAMLGenerator.Feature.MINIMIZE_QUOTES)
            .enable(YAMLGenerator.Feature.INDENT_ARRAYS_WITH_INDICATOR)
            .build();

    @Autowired
    private MockMvc mvc;

    @Test
    void openApiFileIsWhatTheCodeSays() throws Exception {
        Map<String, Object> description = fromCode();
        OpenApiNotes.add(YAML.readValue(NOTES.toFile(), new TypeReference<>() {}), description);
        String expected = YAML.writeValueAsString(description);

        if (!expected.equals(Files.readString(FILE))) {
            Files.writeString(FILE, expected);
            fail("The API is not what openapi.yaml says. The file is now rewritten from the code: "
                    + "if the change is meant, commit it.");
        }
    }

    private Map<String, Object> fromCode() throws Exception {
        byte[] json = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        Map<String, Object> description = YAML.readValue(json, new TypeReference<>() {});
        // A made-up title and the address of the test.
        description.remove("info");
        description.remove("servers");
        return description;
    }
}
