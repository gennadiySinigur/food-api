package com.gennadiysinigur.foodapi.services;

import com.gennadiysinigur.foodapi.models.MyRecipe;
import com.gennadiysinigur.foodapi.web.IdempotencyKeyInvalidException;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Creates a recipe for a client that may repeat the request.
 *
 * Such a client (say, after a timeout while the server was waking up) sends
 * the same Idempotency-Key each time; the first request creates the recipe,
 * and a repeat updates that recipe with what it sent instead of making a copy.
 * If the repeat carries a version (0 is the recipe as created), a recipe
 * edited elsewhere since is not overwritten, see {@link MyRecipeService#update}.
 *
 * When two requests with one key arrive at once, neither is the later one.
 * One creates the recipe; the other gets it if it sent the same, and is
 * refused otherwise, as nothing of it was saved.
 *
 * Not a part of the service, because each step here is a transaction of its own.
 */
@Component
public class SafeCreate {
    /** Keys are short opaque tokens such as UUIDs. */
    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9-]{8,64}");

    private final MyRecipeService service;

    public SafeCreate(MyRecipeService service) {
        this.service = service;
    }

    /** @param created false when the recipe is from an earlier request with the same key. */
    public record Result(MyRecipe recipe, boolean created) {
    }

    /**
     * @param key the Idempotency-Key, null when the request has none: then it always creates a recipe.
     * @throws IdempotencyKeyInvalidException when the key has the wrong form.
     * @throws com.gennadiysinigur.foodapi.web.RecipeChangedException when the recipe was edited
     *         since, or created at the same moment with other content.
     */
    public Result create(String owner, String key, RecipeRequest request) {
        if (key != null && !KEY.matcher(key).matches()) {
            throw new IdempotencyKeyInvalidException();
        }
        // The user may have edited the form before retrying: keep what they sent last.
        Optional<MyRecipe> earlier = service.updateCreated(owner, key, request);
        if (earlier.isPresent()) {
            return new Result(earlier.get(), false);
        }
        try {
            return new Result(service.create(owner, request, key), true);
        } catch (DataIntegrityViolationException race) {
            // The same key arrived twice at once; the other request won.
            return service.findCreatedAtOnce(owner, key, request)
                    .map(recipe -> new Result(recipe, false))
                    .orElseThrow(() -> race);
        }
    }
}
