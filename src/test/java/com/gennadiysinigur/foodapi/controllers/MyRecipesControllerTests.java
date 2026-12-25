package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.TestDatabase;
import com.gennadiysinigur.foodapi.openapi.DescribedAnswers;
import com.gennadiysinigur.foodapi.repositories.MyRecipeRepository;
import com.gennadiysinigur.foodapi.services.MyRecipeService;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasKey;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** End to end through security, validation and the database. */
@SpringBootTest
@ImportTestcontainers(TestDatabase.class)
@AutoConfigureMockMvc
@Import(DescribedAnswers.class)
class MyRecipesControllerTests {
    private static final RequestPostProcessor ANA = jwt().jwt(j -> j.subject("auth0|ana"));
    private static final RequestPostProcessor BOB = jwt().jwt(j -> j.subject("auth0|bob"));

    private static final String OMELETTE = """
            {
              "title": "  Omelette ",
              "category": "Breakfast",
              "imageAddress": "https://example.com/omelette.jpg",
              "ingredients": [
                {"name": "Eggs", "measure": "3"},
                {"name": "Butter", "measure": "10 g"},
                {"name": "Salt", "measure": ""}
              ],
              "steps": ["Beat the eggs.", "Melt the butter.", "Cook for two minutes."]
            }
            """;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MyRecipeRepository repository;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    private String create(RequestPostProcessor user) throws Exception {
        String body = mvc.perform(post("/api/my-recipes").with(user)
                        .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return com.jayway.jsonpath.JsonPath.read(body, "$.id");
    }

    @Test
    void withoutTokenEverythingIs401() throws Exception {
        mvc.perform(get("/api/my-recipes")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/my-recipes").contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/my-recipes/{id}", UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void healthNeedsNoTokenAndOpensNothingElse() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
        mvc.perform(post("/api/health")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/health/anything")).andExpect(status().isUnauthorized());
    }

    @Test
    void createKeepsOrderAndTrims() throws Exception {
        String id = create(ANA);

        mvc.perform(get("/api/my-recipes/{id}", id).with(ANA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Omelette"))
                .andExpect(jsonPath("$.ingredients[0].name").value("Eggs"))
                .andExpect(jsonPath("$.ingredients[1].name").value("Butter"))
                .andExpect(jsonPath("$.ingredients[2].name").value("Salt"))
                .andExpect(jsonPath("$.ingredients[2].measure").doesNotExist())
                .andExpect(jsonPath("$.steps[0]").value("Beat the eggs."))
                .andExpect(jsonPath("$.steps[2]").value("Cook for two minutes."))
                .andExpect(jsonPath("$", not(hasKey("ownerId"))));
    }

    @Test
    void someoneElsesRecipeIsInvisible() throws Exception {
        String id = create(ANA);

        mvc.perform(get("/api/my-recipes").with(BOB)).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/my-recipes/{id}", id).with(BOB)).andExpect(status().isNotFound());
        mvc.perform(put("/api/my-recipes/{id}", id).with(BOB)
                        .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/my-recipes/{id}", id).with(BOB)).andExpect(status().isNotFound());

        mvc.perform(get("/api/my-recipes").with(ANA)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void updateReplacesIngredientsAndSteps() throws Exception {
        String id = create(ANA);
        String changed = """
                {"title": "Cheese omelette",
                 "ingredients": [{"name": "Cheese", "measure": "50 g"}, {"name": "Eggs", "measure": "3"}],
                 "steps": ["Grate the cheese.", "Cook."]}
                """;

        mvc.perform(put("/api/my-recipes/{id}", id).with(ANA)
                        .contentType(MediaType.APPLICATION_JSON).content(changed))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Cheese omelette"))
                .andExpect(jsonPath("$.ingredients", hasSize(2)))
                .andExpect(jsonPath("$.ingredients[0].name").value("Cheese"))
                .andExpect(jsonPath("$.steps", hasSize(2)))
                .andExpect(jsonPath("$.category").doesNotExist());
    }

    @Test
    void deleteRemovesOnlyThatRecipe() throws Exception {
        String first = create(ANA);
        String second = create(ANA);

        mvc.perform(delete("/api/my-recipes/{id}", first).with(ANA)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/my-recipes/{id}", first).with(ANA)).andExpect(status().isNotFound());
        mvc.perform(get("/api/my-recipes/{id}", second).with(ANA)).andExpect(status().isOk());
    }

    @Test
    void oldPathsStillWork() throws Exception {
        mvc.perform(post("/api/my-recipes/add").with(ANA)
                        .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                .andExpect(status().isCreated());
        String id = repository.findAll().get(0).getId().toString();
        mvc.perform(put("/api/my-recipes/{id}/update", id).with(ANA)
                        .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/my-recipes/{id}/delete", id).with(ANA)).andExpect(status().isNoContent());
    }

    /** The site finds the field and the text for the user by these, in the user's language. */
    @Nested
    class InvalidRecipe {
        @Test
        void namesEachWrongFieldAndWhy() throws Exception {
            String body = refused("""
                    {"title": " ", "imageAddress": "javascript:alert(1)",
                     "ingredients": [{"name": "Eggs"}, {"name": ""}], "steps": ["Whisk.", ""]}
                    """);

            assertEquals(Set.of(
                    Map.of("field", "title", "code", "required"),
                    Map.of("field", "imageAddress", "code", "pattern"),
                    Map.of("field", "ingredients[1].name", "code", "required"),
                    Map.of("field", "steps[1]", "code", "required")
            ), Set.copyOf(violations(body)));
            assertEquals(0, repository.count());
        }

        @Test
        void namesTheLargestSizeAllowed() throws Exception {
            String ingredients = String.join(",", Collections.nCopies(101, "{\"name\": \"Eggs\"}"));
            String body = refused("""
                    {"title": "%s", "category": "%s", "imageAddress": "https://example.com/%s",
                     "ingredients": [%s], "steps": ["%s"]}
                    """.formatted("t".repeat(201), "c".repeat(61), "i".repeat(2048), ingredients, "s".repeat(4001)));

            assertEquals(Set.of(
                    Map.of("field", "title", "code", "size", "max", 200),
                    Map.of("field", "category", "code", "size", "max", 60),
                    Map.of("field", "imageAddress", "code", "size", "max", 2048),
                    Map.of("field", "ingredients", "code", "size", "max", 100),
                    Map.of("field", "steps[0]", "code", "size", "max", 4000)
            ), Set.copyOf(violations(body)));
        }

        /** Two constraints fail for a missing list, but there is one thing to do. */
        @Test
        void namesAMissingFieldOnce() throws Exception {
            List<Map<String, Object>> violations = violations(refused("{}"));

            assertEquals(3, violations.size(), violations.toString());
            assertEquals(Set.of(
                    Map.of("field", "title", "code", "required"),
                    Map.of("field", "ingredients", "code", "required"),
                    Map.of("field", "steps", "code", "required")
            ), Set.copyOf(violations));
        }

        /** The scheme of a link has no case, and the form accepts it too. */
        @Test
        void photoLinkMayStartWithCapitals() throws Exception {
            mvc.perform(post("/api/my-recipes").with(ANA).contentType(MediaType.APPLICATION_JSON)
                            .content(OMELETTE.replace("https://", "HTTPS://")))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.imageAddress").value("HTTPS://example.com/omelette.jpg"));
        }

        private String refused(String recipe) throws Exception {
            return mvc.perform(post("/api/my-recipes").with(ANA)
                            .contentType(MediaType.APPLICATION_JSON).content(recipe))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("recipe_invalid"))
                    .andReturn().getResponse().getContentAsString();
        }

        private static List<Map<String, Object>> violations(String body) {
            return com.jayway.jsonpath.JsonPath.read(body, "$.violations");
        }
    }

    @Test
    void malformedIdIs404() throws Exception {
        mvc.perform(get("/api/my-recipes/{id}", "not-a-uuid").with(ANA)).andExpect(status().isNotFound());
    }

    @Test
    void retryWithSameIdempotencyKeyDoesNotDuplicate() throws Exception {
        String key = UUID.randomUUID().toString();
        String first = mvc.perform(post("/api/my-recipes").with(ANA).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String second = mvc.perform(post("/api/my-recipes").with(ANA).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(OMELETTE.replace("Omelette", "Fluffy omelette")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Fluffy omelette"))
                .andReturn().getResponse().getContentAsString();

        String id = com.jayway.jsonpath.JsonPath.read(first, "$.id");
        org.junit.jupiter.api.Assertions.assertEquals(id, com.jayway.jsonpath.JsonPath.read(second, "$.id"));
        mvc.perform(get("/api/my-recipes").with(ANA)).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void idempotencyKeysArePerUser() throws Exception {
        String key = UUID.randomUUID().toString();
        for (RequestPostProcessor user : new RequestPostProcessor[]{ANA, BOB}) {
            mvc.perform(post("/api/my-recipes").with(user).header("Idempotency-Key", key)
                            .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                    .andExpect(status().isCreated());
        }
        mvc.perform(get("/api/my-recipes").with(BOB)).andExpect(jsonPath("$", hasSize(1)));
    }

    /** Saving without the key would leave the client sure that a repeat is safe. */
    @ParameterizedTest
    @ValueSource(strings = {"", "short", "not a key at all", "under_score", "0123456789012345678901234567890123456789012345678901234567890123x"})
    void malformedIdempotencyKeyIsRefused(String key) throws Exception {
        mvc.perform(post("/api/my-recipes").with(ANA).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("idempotency_key_invalid"));
        assertEquals(0, repository.count());
    }

    @Test
    void createWithoutKeyStillMakesNewRecipes() throws Exception {
        create(ANA);
        create(ANA);
        mvc.perform(get("/api/my-recipes").with(ANA)).andExpect(jsonPath("$", hasSize(2)));
    }

    /** A date without a zone is read by browsers as the user's local time. */
    @Nested
    class Dates {
        /** The clocks go forward here in the night to 29 March 2026: 02:30 does not exist on that day. */
        private static final String CHISINAU = "Europe/Chisinau";

        @Autowired
        private JdbcTemplate jdbc;

        private final TimeZone zone = TimeZone.getDefault();

        @AfterEach
        void restoreZone() {
            TimeZone.setDefault(zone);
        }

        @ParameterizedTest
        @ValueSource(strings = {"UTC", CHISINAU})
        void areTheMomentInUtcWhereverTheServerRuns(String serverZone) throws Exception {
            TimeZone.setDefault(TimeZone.getTimeZone(serverZone));

            Instant before = Instant.now().truncatedTo(ChronoUnit.MICROS);
            String id = create(ANA);
            Instant after = Instant.now();

            String recipe = recipe(id);
            for (String field : List.of("createdDate", "lastUpdatedDate")) {
                String date = com.jayway.jsonpath.JsonPath.read(recipe, "$." + field);
                assertTrue(date.matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d(\\.\\d{1,6})?Z"), date);
                Instant moment = Instant.parse(date);
                assertFalse(moment.isBefore(before) || moment.isAfter(after),
                        "%s is not between %s and %s".formatted(date, before, after));
            }
            // The column has no zone, so what it holds must be UTC as well.
            LocalDateTime stored = jdbc.queryForObject(
                    "SELECT created_date::text FROM my_recipe WHERE id = ?",
                    (row, i) -> LocalDateTime.parse(row.getString(1).replace(' ', 'T')), id);
            assertEquals(Instant.parse(com.jayway.jsonpath.JsonPath.read(recipe, "$.createdDate")),
                    stored.toInstant(ZoneOffset.UTC));
        }

        /** Servers in UTC wrote these before the API named the zone. */
        @ParameterizedTest
        @ValueSource(strings = {"UTC", CHISINAU})
        void storedEarlierKeepTheirMoment(String serverZone) throws Exception {
            String id = create(ANA);
            jdbc.update("""
                    UPDATE my_recipe SET created_date = '2026-03-29 02:30:00.123456',
                                         last_updated_date = '2026-07-01 21:05:00'
                    WHERE id = ?""", id);
            TimeZone.setDefault(TimeZone.getTimeZone(serverZone));

            String recipe = recipe(id);

            assertEquals("2026-03-29T02:30:00.123456Z", com.jayway.jsonpath.JsonPath.read(recipe, "$.createdDate"));
            assertEquals("2026-07-01T21:05:00Z", com.jayway.jsonpath.JsonPath.read(recipe, "$.lastUpdatedDate"));
        }

        /** Otherwise a client that compares dates would take its own new recipe for a changed one. */
        @Test
        void areTheSameInTheAnswerToACreateAndLater() throws Exception {
            String created = mvc.perform(post("/api/my-recipes").with(ANA)
                            .contentType(MediaType.APPLICATION_JSON).content(OMELETTE))
                    .andReturn().getResponse().getContentAsString();

            String later = recipe(com.jayway.jsonpath.JsonPath.read(created, "$.id"));

            assertEquals((Object) com.jayway.jsonpath.JsonPath.read(created, "$.createdDate"),
                    com.jayway.jsonpath.JsonPath.read(later, "$.createdDate"));
            assertEquals((Object) com.jayway.jsonpath.JsonPath.read(created, "$.lastUpdatedDate"),
                    com.jayway.jsonpath.JsonPath.read(later, "$.lastUpdatedDate"));
        }

        private String recipe(String id) throws Exception {
            return mvc.perform(get("/api/my-recipes/{id}", id).with(ANA))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
        }
    }

    /** The list carries only what the site shows in it; the whole recipe comes from its own address. */
    @Nested
    class ListOfRecipes {
        @Autowired
        private EntityManagerFactory entityManagerFactory;

        @Test
        void takesOneQueryHoweverManyRecipesThereAre() throws Exception {
            Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
            List<Long> queries = new ArrayList<>();
            for (int count : new int[]{0, 1, 5}) {
                while (repository.count() < count) {
                    create(ANA);
                }
                statistics.setStatisticsEnabled(true);
                statistics.clear();
                try {
                    list(ANA).andExpect(jsonPath("$", hasSize(count)));
                    queries.add(statistics.getPrepareStatementCount());
                } finally {
                    statistics.setStatisticsEnabled(false);
                }
            }

            assertEquals(List.of(1L, 1L, 1L), queries, "queries for 0, 1 and 5 recipes");
        }

        @Test
        void carriesOnlyWhatTheListShows() throws Exception {
            String id = create(ANA);

            String body = list(ANA)
                    .andExpect(jsonPath("$[0].id").value(id))
                    .andExpect(jsonPath("$[0].title").value("Omelette"))
                    .andExpect(jsonPath("$[0].category").value("Breakfast"))
                    .andExpect(jsonPath("$[0].imageAddress").value("https://example.com/omelette.jpg"))
                    .andReturn().getResponse().getContentAsString();

            Map<String, Object> first = com.jayway.jsonpath.JsonPath.read(body, "$[0]");
            assertEquals(Set.of("id", "title", "category", "imageAddress"), first.keySet());
        }

        @Test
        void isNewestFirstAndHoldsOnlyTheUsersOwn() throws Exception {
            String first = create(ANA);
            String second = create(ANA);
            String bobs = create(BOB);
            String third = create(ANA);

            list(ANA).andExpect(jsonPath("$[*].id", contains(third, second, first)));
            list(BOB).andExpect(jsonPath("$[*].id", contains(bobs)));
        }

        private ResultActions list(RequestPostProcessor user) throws Exception {
            return mvc.perform(get("/api/my-recipes").with(user)).andExpect(status().isOk());
        }
    }

    /** What two devices do: both read the recipe, both change it. */
    @Nested
    class EditedInTwoPlaces {
        @Autowired
        private MyRecipeService service;

        @Autowired
        private TransactionTemplate transactions;

        @Autowired
        private JdbcTemplate jdbc;

        @Test
        void secondEditFromTheSameVersionIsRefused() throws Exception {
            Object id = read(created(null, 0), "$.id");

            put(id, recipe("From the phone", "Eggs", "Whisk."), 0).andExpect(status().isOk());
            put(id, recipe("From the laptop", "Milk", "Pour."), 0)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("recipe_changed"))
                    .andExpect(jsonPath("$.current.title").value("From the phone"))
                    .andExpect(jsonPath("$.current.ingredients[0].name").value("Eggs"))
                    .andExpect(jsonPath("$.current.steps[0]").value("Whisk."))
                    .andExpect(jsonPath("$.current.version").value(1));

            stored(id).andExpect(jsonPath("$.title").value("From the phone"));
        }

        @Test
        void editFromTheCurrentVersionIsSaved() throws Exception {
            Object id = read(created(null, 0), "$.id");

            put(id, recipe("First", "Eggs", "Whisk."), 0).andExpect(jsonPath("$.version").value(1));
            put(id, recipe("Second", "Eggs", "Whisk."), 1)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.version").value(2));
        }

        @Test
        void changingOnlyIngredientsOrOnlyStepsRaisesTheVersion() throws Exception {
            String before = created(null, 0);
            Object id = read(before, "$.id");

            String after = put(id, recipe("Omelette", "Milk", "Whisk."), 0)
                    .andExpect(jsonPath("$.version").value(1))
                    .andReturn().getResponse().getContentAsString();
            assertNotEquals((Object) read(before, "$.lastUpdatedDate"), read(after, "$.lastUpdatedDate"));
            put(id, recipe("Omelette", "Milk", "Fold."), 1).andExpect(jsonPath("$.version").value(2));
            put(id, recipe("Omelette", "Milk", "Whisk."), 1).andExpect(status().isConflict());
        }

        /** The first answer was lost, so the client asks again with the version it knows. */
        @Test
        void repeatingASavedEditIsNotAConflict() throws Exception {
            Object id = read(created(null, 0), "$.id");
            String edit = recipe("Cheese omelette", "Cheese", "Grate.");

            put(id, edit, 0).andExpect(status().isOk());
            put(id, edit, 0)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.version").value(1));
        }

        @Test
        void editWithoutAVersionStillReplacesWhateverIsThere() throws Exception {
            Object id = read(created(null, 0), "$.id");

            put(id, recipe("New site", "Eggs", "Whisk."), 0).andExpect(status().isOk());
            put(id, recipe("Old tab", "Milk", "Pour."), null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Old tab"));
            put(id, recipe("New site again", "Eggs", "Whisk."), 1).andExpect(status().isConflict());
        }

        @Test
        void repeatedCreateDoesNotReplaceALaterEdit() throws Exception {
            String key = UUID.randomUUID().toString();
            Object id = read(created(key, 0), "$.id");
            put(id, recipe("From the phone", "Eggs", "Whisk."), 0).andExpect(status().isOk());

            create(key, recipe("Omelette with milk", "Milk", "Pour."), 0)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.current.id").value(id))
                    .andExpect(jsonPath("$.current.title").value("From the phone"));
            create(key, recipe("Omelette with milk", "Milk", "Pour."), 1)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.version").value(2));
        }

        @Test
        void repeatedCreateUpdatesAnUntouchedRecipe() throws Exception {
            String key = UUID.randomUUID().toString();
            created(key, 0);

            create(key, recipe("Fluffy omelette", "Eggs", "Whisk."), 0)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Fluffy omelette"));
            // Old tabs send no version.
            create(key, recipe("Fluffier omelette", "Eggs", "Whisk."), null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Fluffier omelette"));
        }

        @Test
        void simultaneousEditsFromTheSameVersionSaveOnlyOne() throws Exception {
            Object id = read(created(null, 0), "$.id");
            List<Integer> answers = atOnce(8, n -> put(id, recipe("Edit " + n, "Eggs " + n, "Whisk."), 0)
                    .andReturn().getResponse().getStatus());

            assertEquals(1, answers.stream().filter(s -> s == 200).count(), answers.toString());
            assertEquals(7, answers.stream().filter(s -> s == 409).count(), answers.toString());
            stored(id).andExpect(jsonPath("$.version").value(1));
        }

        @Test
        void simultaneousEditsWithoutAVersionAllSucceed() throws Exception {
            Object id = read(created(null, 0), "$.id");
            List<Integer> answers = atOnce(8, n -> put(id, recipe("Edit " + n, "Eggs " + n, "Whisk."), null)
                    .andReturn().getResponse().getStatus());

            assertEquals(List.of(200), answers.stream().distinct().toList());
            stored(id).andExpect(jsonPath("$.ingredients", hasSize(1)));
        }

        /** Neither text is the later one, so the client that wasn't saved has to hear about it. */
        @Test
        void simultaneousCreateWithAnotherTextIsRefusedAndNotLost() throws Exception {
            String key = UUID.randomUUID().toString();
            String withMilk = recipe("Omelette with milk", "Milk", "Pour.");

            createWhileAnotherIsBeingSaved(key, withMilk, 0)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.code").value("recipe_changed"))
                    .andExpect(jsonPath("$.current.title").value("Omelette"))
                    .andExpect(jsonPath("$.current.version").value(0));
            assertEquals("Omelette", repository.findAll().getFirst().getTitle());

            // What the site does when it recognises its own earlier text in "current".
            create(key, withMilk, 0)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Omelette with milk"))
                    .andExpect(jsonPath("$.version").value(1));
            assertEquals(1, repository.count());
        }

        @Test
        void simultaneousCreateFromAnOldTabIsRefusedAndNotLost() throws Exception {
            String key = UUID.randomUUID().toString();
            String withMilk = recipe("Omelette with milk", "Milk", "Pour.");

            createWhileAnotherIsBeingSaved(key, withMilk, null).andExpect(status().isConflict());
            create(key, withMilk, null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Omelette with milk"));
        }

        @Test
        void simultaneousCreateWithTheSameTextIsARepeat() throws Exception {
            createWhileAnotherIsBeingSaved(UUID.randomUUID().toString(), recipe("Omelette", "Eggs", "Whisk."), 0)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.title").value("Omelette"))
                    .andExpect(jsonPath("$.version").value(0));
            assertEquals(1, repository.count());
        }

        /**
         * Sends the recipe at the worst moment: the omelette with the same key
         * is stored but not committed, so this request doesn't see it, tries to
         * create the recipe too and waits for the database to choose.
         */
        private ResultActions createWhileAnotherIsBeingSaved(String key, String recipe, Integer version)
                throws Exception {
            RecipeRequest omelette = new RecipeRequest("Omelette", null, null,
                    List.of(new RecipeRequest.IngredientDto("Eggs", null)), List.of("Whisk."), 0L);
            try (ExecutorService thread = Executors.newSingleThreadExecutor()) {
                Future<ResultActions> answer = transactions.execute(transaction -> {
                    service.create("auth0|ana", omelette, key);
                    Future<ResultActions> sent = thread.submit(() -> create(key, recipe, version));
                    await().until(() -> jdbc.queryForObject(
                            "SELECT count(*) FROM pg_locks WHERE NOT granted", Integer.class) > 0);
                    return sent;
                });
                return answer.get(30, TimeUnit.SECONDS);
            }
        }

        private String created(String key, Integer version) throws Exception {
            return create(key, recipe("Omelette", "Eggs", "Whisk."), version)
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.version").value(0))
                    .andReturn().getResponse().getContentAsString();
        }

        private ResultActions create(String key, String recipe, Integer version) throws Exception {
            var request = post("/api/my-recipes").with(ANA)
                    .contentType(MediaType.APPLICATION_JSON).content(withVersion(recipe, version));
            return mvc.perform(key == null ? request : request.header("Idempotency-Key", key));
        }

        private ResultActions put(Object id, String recipe, Integer version) throws Exception {
            return mvc.perform(MockMvcRequestBuilders.put("/api/my-recipes/{id}", id).with(ANA)
                    .contentType(MediaType.APPLICATION_JSON).content(withVersion(recipe, version)));
        }

        private ResultActions stored(Object id) throws Exception {
            return mvc.perform(get("/api/my-recipes/{id}", id).with(ANA)).andExpect(status().isOk());
        }

        private static String recipe(String title, String ingredient, String step) {
            return """
                    {"title": "%s", "ingredients": [{"name": "%s"}], "steps": ["%s"]}
                    """.formatted(title, ingredient, step);
        }

        private static String withVersion(String recipe, Integer version) {
            return version == null ? recipe : recipe.replaceFirst("\\{", "{\"version\": " + version + ", ");
        }

        private static Object read(String json, String path) {
            return com.jayway.jsonpath.JsonPath.read(json, path);
        }

        private static List<Integer> atOnce(int count, Request request) throws Exception {
            CountDownLatch start = new CountDownLatch(1);
            try (ExecutorService threads = Executors.newFixedThreadPool(count)) {
                List<Future<Integer>> answers = IntStream.range(0, count)
                        .mapToObj(n -> threads.submit(() -> {
                            start.await();
                            return request.send(n);
                        }))
                        .toList();
                start.countDown();
                List<Integer> statuses = new ArrayList<>();
                for (Future<Integer> answer : answers) {
                    statuses.add(answer.get(30, TimeUnit.SECONDS));
                }
                return statuses;
            }
        }

        private interface Request {
            int send(int n) throws Exception;
        }
    }
}
