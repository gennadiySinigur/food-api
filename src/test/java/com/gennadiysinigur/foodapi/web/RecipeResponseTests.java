package com.gennadiysinigur.foodapi.web;

import com.gennadiysinigur.foodapi.models.MyRecipe;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class RecipeResponseTests {
    @Test
    void oldInstructionTextBecomesSteps() {
        MyRecipe recipe = new MyRecipe();
        recipe.setTitle("Old one");
        recipe.setInstruction("Boil water.\r\n\r\n  Add pasta.  \nDrain.");

        assertThat(RecipeResponse.from(recipe).steps()).containsExactly("Boil water.", "Add pasta.", "Drain.");
    }
}
