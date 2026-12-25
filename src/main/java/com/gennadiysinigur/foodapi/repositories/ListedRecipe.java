package com.gennadiysinigur.foodapi.repositories;

import com.gennadiysinigur.foodapi.web.ListCursor;
import com.gennadiysinigur.foodapi.web.RecipeSummary;

import java.time.Instant;
import java.util.UUID;

/**
 * A {@link RecipeSummary} with its place in the list.
 *
 * The repository selects these columns by the names of the components.
 */
public record ListedRecipe(UUID id, String title, String category, String imageAddress, Instant createdDate) {
    public RecipeSummary summary() {
        return new RecipeSummary(id, title, category, imageAddress);
    }

    public ListCursor cursor() {
        return new ListCursor(createdDate, id);
    }
}
