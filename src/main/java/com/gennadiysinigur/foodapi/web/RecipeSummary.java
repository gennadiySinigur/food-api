package com.gennadiysinigur.foodapi.web;

import java.util.UUID;

/**
 * A recipe in the list: only what the list shows. Ingredients and steps are
 * in {@link RecipeResponse}, which reads two more tables for every recipe.
 *
 * The repository selects these columns by the names of the components.
 */
public record RecipeSummary(
        UUID id,
        String title,
        String category,
        String imageAddress
) {
}
