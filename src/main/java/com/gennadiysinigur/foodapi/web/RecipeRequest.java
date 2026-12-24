package com.gennadiysinigur.foodapi.web;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** What a client may send for a recipe. The owner always comes from the token. */
public record RecipeRequest(
        @NotBlank @Size(max = 200) String title,
        @Size(max = 60) String category,
        @Size(max = 2048)
        @Pattern(regexp = "^(https?://\\S+)?$", message = "must be an http or https link")
        String imageAddress,
        @NotNull @NotEmpty @Size(max = 100) List<@NotNull @Valid IngredientDto> ingredients,
        @NotNull @NotEmpty @Size(max = 100) List<@NotBlank @Size(max = 4000) String> steps
) {
    public record IngredientDto(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 100) String measure
    ) {
    }
}
