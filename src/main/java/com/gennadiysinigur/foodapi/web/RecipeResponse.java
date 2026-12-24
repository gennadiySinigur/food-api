package com.gennadiysinigur.foodapi.web;

import com.gennadiysinigur.foodapi.models.MyRecipe;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public record RecipeResponse(
        UUID id,
        String title,
        String category,
        String imageAddress,
        List<RecipeRequest.IngredientDto> ingredients,
        List<String> steps,
        LocalDateTime createdDate,
        LocalDateTime lastUpdatedDate,
        long version
) {
    public static RecipeResponse from(MyRecipe recipe) {
        return new RecipeResponse(
                recipe.getId(),
                recipe.getTitle(),
                recipe.getCategory(),
                recipe.getImageAddress(),
                recipe.getIngredientLines().stream()
                        .map(line -> new RecipeRequest.IngredientDto(line.getName(), line.getMeasure()))
                        .toList(),
                steps(recipe),
                recipe.getCreatedDate(),
                recipe.getLastUpdatedDate(),
                recipe.getVersion()
        );
    }

    /** Steps as stored, or the old free-text instruction split by line. */
    private static List<String> steps(MyRecipe recipe) {
        if (!recipe.getSteps().isEmpty() || recipe.getInstruction() == null) {
            return List.copyOf(recipe.getSteps());
        }
        return Arrays.stream(recipe.getInstruction().split("\\R+"))
                .map(String::strip)
                .filter(line -> !line.isEmpty())
                .toList();
    }
}
