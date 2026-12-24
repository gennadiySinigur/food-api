package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.TestDatabase;
import com.gennadiysinigur.foodapi.repositories.MyRecipeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.context.ImportTestcontainers;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.hasKey;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** End to end through security, validation and the database. */
@SpringBootTest
@ImportTestcontainers(TestDatabase.class)
@AutoConfigureMockMvc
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

    @Test
    void invalidRecipeIs400WithFieldErrors() throws Exception {
        String invalid = """
                {"title": " ", "imageAddress": "javascript:alert(1)", "ingredients": [], "steps": [""]}
                """;

        mvc.perform(post("/api/my-recipes").with(ANA)
                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.imageAddress").exists())
                .andExpect(jsonPath("$.errors.ingredients").exists())
                .andExpect(jsonPath("$.errors['steps[0]']").exists());
        org.assertj.core.api.Assertions.assertThat(repository.count()).isZero();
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

    @Test
    void createWithoutKeyStillMakesNewRecipes() throws Exception {
        create(ANA);
        create(ANA);
        mvc.perform(get("/api/my-recipes").with(ANA)).andExpect(jsonPath("$", hasSize(2)));
    }
}
