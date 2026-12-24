package com.gennadiysinigur.foodapi.web;

/** An edit was made from an outdated version of the recipe. Nothing was changed. */
public class RecipeChangedException extends RuntimeException {
    /** A response and not the entity, which can't be read once the transaction is rolled back. */
    private final transient RecipeResponse current;

    public RecipeChangedException(RecipeResponse current) {
        super("Recipe " + current.id() + " is now at version " + current.version());
        this.current = current;
    }

    /** The recipe as it is stored now. */
    public RecipeResponse getCurrent() {
        return current;
    }
}
