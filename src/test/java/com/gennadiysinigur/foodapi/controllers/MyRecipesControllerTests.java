package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.models.MyRecipe;
import com.gennadiysinigur.foodapi.services.MyRecipeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MyRecipesController.class)
class MyRecipesControllerTests {
    private static final UUID ID = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private MyRecipeService myRecipeService;

    @Test
    void updateReturnsUpdatedRecipe() throws Exception {
        MyRecipe recipe = new MyRecipe();
        recipe.setTitle("Omelette");
        when(myRecipeService.updateRecipe(eq(ID), any())).thenReturn(recipe);

        mockMvc.perform(put("/api/my-recipes/{id}/update", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Omelette\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Omelette"));
    }

    @Test
    void updateReturnsNotFoundForUnknownRecipe() throws Exception {
        when(myRecipeService.updateRecipe(eq(ID), any())).thenReturn(null);

        mockMvc.perform(put("/api/my-recipes/{id}/update", ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Omelette\"}"))
                .andExpect(status().isNotFound());
    }
}
