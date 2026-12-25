package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.TestDatabase;
import com.gennadiysinigur.foodapi.openapi.DescribedAnswers;
import com.gennadiysinigur.foodapi.repositories.MyRecipeRepository;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * What /api/v1 does otherwise than the old addresses, and that both work on the same recipes.
 * {@link MyRecipesControllerTests} checks the old addresses and the code that they share.
 */
@SpringBootTest
@ImportTestcontainers(TestDatabase.class)
@AutoConfigureMockMvc
@Import(DescribedAnswers.class)
class MyRecipesV1ControllerTests {
    private static final RequestPostProcessor ANA = jwt().jwt(j -> j.subject("auth0|ana"));
    private static final RequestPostProcessor BOB = jwt().jwt(j -> j.subject("auth0|bob"));

    private static final String V1 = "/api/v1/my-recipes";
    private static final String OLD = "/api/my-recipes";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MyRecipeRepository repository;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    @Test
    void withoutTokenEverythingIs401() throws Exception {
        mvc.perform(get(V1)).andExpect(status().isUnauthorized());
        mvc.perform(json(post(V1), recipe("Omelette", 0))).andExpect(status().isUnauthorized());
        mvc.perform(json(put(V1 + "/{id}", UUID.randomUUID()), recipe("Omelette", 0)))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete(V1 + "/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    /** Behind the site's proxy the API would name its own host, which the browser never talks to. */
    @Test
    void createdRecipeIsAtItsLocationWithoutAHost() throws Exception {
        String location = mvc.perform(json(post(V1).with(ANA), recipe("Omelette", 0)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getHeader("Location");

        assertTrue(location.startsWith(V1 + "/"), location);
        mvc.perform(get(location).with(ANA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Omelette"));
    }

    @Test
    void someoneElsesRecipeIsInvisible() throws Exception {
        Object id = created("Omelette");

        mvc.perform(get(V1).with(BOB)).andExpect(jsonPath("$.items", hasSize(0)));
        mvc.perform(get(V1 + "/{id}", id).with(BOB)).andExpect(status().isNotFound());
        mvc.perform(json(put(V1 + "/{id}", id).with(BOB), recipe("Bob's", 0))).andExpect(status().isNotFound());
        mvc.perform(delete(V1 + "/{id}", id).with(BOB)).andExpect(status().isNotFound());
        stored(id).andExpect(jsonPath("$.title").value("Omelette"));
    }

    @Test
    void deleteNeedsNoVersion() throws Exception {
        Object id = created("Omelette");

        mvc.perform(delete(V1 + "/{id}", id).with(ANA)).andExpect(status().isNoContent());
        mvc.perform(delete(V1 + "/{id}", id).with(ANA)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {V1, OLD})
    void allowedOriginsMayCallIt(String address) throws Exception {
        for (String path : List.of(address, address + "/" + UUID.randomUUID())) {
            mvc.perform(options(path)
                            .header("Origin", "http://localhost:4200")
                            .header("Access-Control-Request-Method", "PUT")
                            .header("Access-Control-Request-Headers", "Authorization, Content-Type, Idempotency-Key"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:4200"));
            mvc.perform(options(path)
                            .header("Origin", "https://elsewhere.example")
                            .header("Access-Control-Request-Method", "PUT"))
                    .andExpect(status().isForbidden());
        }
    }

    @Nested
    class ListOfRecipes {
        private static final int LIMIT = 200;

        @Autowired
        private JdbcTemplate jdbc;

        @Autowired
        private EntityManagerFactory entityManagerFactory;

        private final TimeZone zone = TimeZone.getDefault();

        @AfterEach
        void restoreZone() {
            TimeZone.setDefault(zone);
        }

        @Test
        void isAnObjectAlsoWhenEmpty() throws Exception {
            list(null).andExpect(content().json("""
                    {"items": [], "nextCursor": null}
                    """));
        }

        @Test
        void carriesOnlyWhatTheListShows() throws Exception {
            Object id = created("Omelette");

            String body = list(null).andReturn().getResponse().getContentAsString();

            Map<String, Object> first = JsonPath.read(body, "$.items[0]");
            assertEquals(Set.of("id", "title", "category", "imageAddress"), first.keySet());
            assertEquals(id, first.get("id"));
            assertNull(JsonPath.read(body, "$.nextCursor"));
        }

        /** Three recipes at a time share their moment, and such three lie across the end of each part. */
        @ParameterizedTest
        @CsvSource({"200, 1, UTC", "201, 2, UTC", "401, 3, UTC", "401, 3, Europe/Chisinau"})
        void comesInPartsWithEveryRecipeOnce(int recipes, int parts, String serverZone) throws Exception {
            store(recipes);
            TimeZone.setDefault(TimeZone.getTimeZone(serverZone));

            List<List<String>> got = new ArrayList<>();
            String cursor = null;
            do {
                String body = list(cursor).andReturn().getResponse().getContentAsString();
                got.add(JsonPath.read(body, "$.items[*].id"));
                cursor = JsonPath.read(body, "$.nextCursor");
            } while (cursor != null && got.size() < 10);

            assertEquals(parts, got.size());
            assertEquals(newestFirst(), got.stream().flatMap(List::stream).toList());
            assertTrue(got.stream().allMatch(part -> part.size() <= LIMIT));
        }

        @Test
        void takesOneQueryForEachPart() throws Exception {
            store(LIMIT + 1);
            Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
            statistics.setStatisticsEnabled(true);
            try {
                statistics.clear();
                String cursor = cursor(list(null));
                assertEquals(1, statistics.getPrepareStatementCount());
                statistics.clear();
                list(cursor).andExpect(jsonPath("$.items", hasSize(1)));
                assertEquals(1, statistics.getPrepareStatementCount());
            } finally {
                statistics.setStatisticsEnabled(false);
            }
        }

        /** Another device may change the list between two parts. */
        @Test
        void goesOnFromTheSamePlaceWhenTheListChangesMeanwhile() throws Exception {
            store(LIMIT + 1);
            List<String> before = newestFirst();
            String cursor = cursor(list(null));

            jdbc.update("DELETE FROM my_recipe WHERE id = ?", before.get(LIMIT - 1));
            created("Added meanwhile");

            list(cursor)
                    .andExpect(jsonPath("$.items", hasSize(1)))
                    .andExpect(jsonPath("$.items[0].id").value(before.getLast()));
        }

        @Test
        void cursorOpensNobodyElsesRecipes() throws Exception {
            store(LIMIT + 1);
            String anas = cursor(list(null));

            mvc.perform(get(V1).param("cursor", anas).with(BOB)).andExpect(jsonPath("$.items", hasSize(0)));
        }

        /** An empty list instead would look like the end, and the rest would be missing without a word. */
        @ParameterizedTest
        @ValueSource(strings = {"", "2", "not base64!", "MjAyNi0xMi0yNFQxNDowNToxMVo", "eCB5"})
        void otherCursorsAreRefused(String cursor) throws Exception {
            mvc.perform(get(V1).param("cursor", cursor).with(ANA))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("cursor_invalid"));
        }

        /** In the night when the clocks go forward in Chisinau, where 02:30 does not exist. */
        private void store(int count) {
            jdbc.update("""
                    INSERT INTO my_recipe (id, owner_id, title, created_date)
                    SELECT gen_random_uuid()::text, 'auth0|ana', 'Recipe ' || n,
                           timestamp '2026-03-29 02:30:00.123456' + (n / 3) * interval '1 microsecond'
                    FROM generate_series(1, ?) n""", count);
        }

        private List<String> newestFirst() {
            return jdbc.queryForList("SELECT id FROM my_recipe ORDER BY created_date DESC, id DESC", String.class);
        }

        private ResultActions list(String cursor) throws Exception {
            MockHttpServletRequestBuilder request = get(V1).with(ANA);
            return mvc.perform(cursor == null ? request : request.param("cursor", cursor)).andExpect(status().isOk());
        }

        private static String cursor(ResultActions list) throws Exception {
            return JsonPath.read(list.andReturn().getResponse().getContentAsString(), "$.nextCursor");
        }
    }

    @Nested
    class Version {
        @ParameterizedTest
        @ValueSource(strings = {"", "\"version\": null,", "\"verison\": 0,"})
        void isRequiredInAnEdit(String version) throws Exception {
            Object id = created("Omelette");

            mvc.perform(json(put(V1 + "/{id}", id).with(ANA), recipeWith("From a script", version)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("version_required"));

            stored(id).andExpect(jsonPath("$.title").value("Omelette")).andExpect(jsonPath("$.version").value(0));
        }

        @ParameterizedTest
        @ValueSource(strings = {"", "\"version\": null,", "\"verison\": 0,"})
        void isRequiredInACreateThatMayBeRepeated(String version) throws Exception {
            mvc.perform(json(post(V1).with(ANA).header("Idempotency-Key", UUID.randomUUID()),
                            recipeWith("Omelette", version)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("version_required"));

            assertEquals(0, repository.count());
        }

        @Test
        void isNotNeededInACreateWithoutAKey() throws Exception {
            mvc.perform(json(post(V1).with(ANA), recipeWith("Omelette", ""))).andExpect(status().isCreated());
        }

        /** The fields come first: they are what a user can correct. */
        @Test
        void isAskedForOnceTheFieldsAreRight() throws Exception {
            mvc.perform(json(put(V1 + "/{id}", created("Omelette")).with(ANA), "{}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("recipe_invalid"));
        }

        @Test
        void refusesAnEditFromAnOutdatedOne() throws Exception {
            Object id = created("Omelette");

            edit(V1, id, "From the phone", 0).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
            edit(V1, id, "From the laptop", 0)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("recipe_changed"))
                    .andExpect(jsonPath("$.current.title").value("From the phone"))
                    .andExpect(jsonPath("$.current.version").value(1));
            edit(V1, id, "From the laptop", 1).andExpect(status().isOk());
        }

        /** What the site sends when a draft doesn't say which version it was started from. */
        @Test
        void thatNoRecipeHasIsAnOutdatedOne() throws Exception {
            edit(V1, created("Omelette"), "Old draft", -1)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.current.title").value("Omelette"));
        }

        @Test
        void repeatOfASavedEditIsNotAConflict() throws Exception {
            Object id = created("Omelette");

            edit(V1, id, "Cheese omelette", 0).andExpect(status().isOk());
            edit(V1, id, "Cheese omelette", 0).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        }
    }

    /** The site moves to /api/v1 while tabs with the old addresses are still open. */
    @Nested
    class TogetherWithTheOldAddresses {
        /** The request was cut off, the user reloaded the page, and the draft kept the key. */
        @ParameterizedTest
        @CsvSource({OLD + ", " + V1, V1 + ", " + OLD})
        void createSentOnceToEachMakesOneRecipe(String first, String second) throws Exception {
            String key = UUID.randomUUID().toString();

            create(first, key, "Omelette").andExpect(status().isCreated());
            create(second, key, "Omelette").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
            create(second, key, "Fluffy omelette")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Fluffy omelette"));

            assertEquals(1, repository.count());
        }

        @ParameterizedTest
        @CsvSource({OLD + ", " + V1, V1 + ", " + OLD})
        void editSentOnceToEachIsSavedOnce(String first, String second) throws Exception {
            Object id = created("Omelette");

            edit(first, id, "Cheese omelette", 0).andExpect(status().isOk());
            edit(second, id, "Cheese omelette", 0)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.version").value(1));
        }

        @Test
        void editFromAnOldTabWithoutAVersionIsNotLostToANewOne() throws Exception {
            Object id = created("Omelette");

            mvc.perform(json(put(OLD + "/{id}", id).with(ANA), recipeWith("Old tab", ""))).andExpect(status().isOk());
            edit(V1, id, "New tab", 0)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.current.title").value("Old tab"));
        }

        @Test
        void oldListStaysAnArrayWithEveryRecipe() throws Exception {
            Object id = created("Omelette");

            mvc.perform(get(OLD).with(ANA))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].id").value(id));
        }
    }

    private Object created(String title) throws Exception {
        String body = mvc.perform(json(post(V1).with(ANA), recipe(title, 0)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private ResultActions create(String address, String key, String title) throws Exception {
        return mvc.perform(json(post(address).with(ANA).header("Idempotency-Key", key), recipe(title, 0)));
    }

    private ResultActions edit(String address, Object id, String title, int version) throws Exception {
        return mvc.perform(json(put(address + "/{id}", id).with(ANA), recipe(title, version)));
    }

    private ResultActions stored(Object id) throws Exception {
        return mvc.perform(get(V1 + "/{id}", id).with(ANA)).andExpect(status().isOk());
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String recipe(String title, int version) {
        return recipeWith(title, "\"version\": " + version + ",");
    }

    private static String recipeWith(String title, String version) {
        return """
                {%s "title": "%s", "ingredients": [{"name": "Eggs"}], "steps": ["Whisk."]}
                """.formatted(version, title);
    }
}
