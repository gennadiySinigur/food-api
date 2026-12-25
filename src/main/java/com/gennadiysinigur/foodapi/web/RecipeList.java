package com.gennadiysinigur.foodapi.web;

import java.util.List;

/**
 * A part of the user's recipes, newest first.
 *
 * @param nextCursor asks for the part after this one, see {@link ListCursor}. Null when this is the last.
 */
public record RecipeList(List<RecipeSummary> items, String nextCursor) {
}
