package com.gennadiysinigur.foodapi.services;

import com.gennadiysinigur.foodapi.models.IngredientLine;
import com.gennadiysinigur.foodapi.models.MyRecipe;
import com.gennadiysinigur.foodapi.repositories.ListedRecipe;
import com.gennadiysinigur.foodapi.repositories.MyRecipeRepository;
import com.gennadiysinigur.foodapi.web.ListCursor;
import com.gennadiysinigur.foodapi.web.RecipeChangedException;
import com.gennadiysinigur.foodapi.web.RecipeList;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import com.gennadiysinigur.foodapi.web.RecipeResponse;
import com.gennadiysinigur.foodapi.web.RecipeSummary;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Recipes are personal: every method takes the owner's id, and a recipe that
 * belongs to someone else behaves as if it did not exist.
 */
@Service
@Transactional
public class MyRecipeService {
    /** The most recipes in one {@link RecipeList}. */
    static final int LIST_LIMIT = 200;

    private final MyRecipeRepository repository;

    public MyRecipeService(MyRecipeRepository repository) {
        this.repository = repository;
    }

    /** All recipes at once, for the old addresses. */
    @Transactional(readOnly = true)
    public List<RecipeSummary> list(String ownerId) {
        return repository.findAllByOwnerIdOrderByCreatedDateDesc(ownerId);
    }

    /** @param after where the previous part ended, null for the first one. */
    @Transactional(readOnly = true)
    public RecipeList list(String ownerId, ListCursor after) {
        // One more than fits, to know whether anything is left.
        Limit limit = Limit.of(LIST_LIMIT + 1);
        List<ListedRecipe> found = after == null
                ? repository.findByOwnerIdOrderByCreatedDateDescIdDesc(ownerId, limit)
                : repository.findListedAfter(ownerId, after.createdDate(), after.id(), limit);
        boolean more = found.size() > LIST_LIMIT;
        List<ListedRecipe> part = more ? found.subList(0, LIST_LIMIT) : found;
        return new RecipeList(
                part.stream().map(ListedRecipe::summary).toList(),
                more ? part.getLast().cursor().text() : null);
    }

    @Transactional(readOnly = true)
    public Optional<MyRecipe> get(String ownerId, UUID id) {
        return repository.findByIdAndOwnerId(id, ownerId);
    }

    public MyRecipe create(String ownerId, RecipeRequest request) {
        return create(ownerId, request, null);
    }

    /**
     * @throws org.springframework.dao.DataIntegrityViolationException when this owner already
     *         created a recipe with the same request key. See {@link #findCreatedAtOnce}.
     */
    public MyRecipe create(String ownerId, RecipeRequest request, String requestKey) {
        MyRecipe recipe = new MyRecipe();
        recipe.setOwnerId(ownerId);
        recipe.setRequestKey(requestKey);
        apply(recipe, request);
        return repository.saveAndFlush(recipe);
    }

    /**
     * The recipe that another request with the same key created while this one tried to.
     *
     * Unlike {@link #updateCreated} it never changes the recipe: nobody knows which of the two
     * the user sent last, and the other one may already have been told that it is saved.
     *
     * @throws RecipeChangedException when the other request sent something else.
     */
    @Transactional(readOnly = true)
    public Optional<MyRecipe> findCreatedAtOnce(String ownerId, String requestKey, RecipeRequest request) {
        if (requestKey == null) {
            return Optional.empty();
        }
        Optional<MyRecipe> created = repository.findByOwnerIdAndRequestKey(ownerId, requestKey);
        created.filter(recipe -> !holds(recipe, request)).ifPresent(recipe -> {
            throw new RecipeChangedException(RecipeResponse.from(recipe));
        });
        return created;
    }

    /** @throws RecipeChangedException when the request was made from an outdated version. */
    public Optional<MyRecipe> update(String ownerId, UUID id, RecipeRequest request) {
        return repository.findLockedByIdAndOwnerId(id, ownerId).map(recipe -> change(recipe, request));
    }

    /** Like {@link #update}, for the recipe this owner created with the given request key, if any. */
    public Optional<MyRecipe> updateCreated(String ownerId, String requestKey, RecipeRequest request) {
        return requestKey == null
                ? Optional.empty()
                : repository.findLockedByOwnerIdAndRequestKey(ownerId, requestKey)
                        .map(recipe -> change(recipe, request));
    }

    /** @return false when there was no such recipe for this owner. */
    public boolean delete(String ownerId, UUID id) {
        return repository.findLockedByIdAndOwnerId(id, ownerId)
                .map(recipe -> {
                    repository.delete(recipe);
                    return true;
                })
                .orElse(false);
    }

    private MyRecipe change(MyRecipe recipe, RecipeRequest request) {
        if (holds(recipe, request)) {
            return recipe;
        }
        if (request.version() != null && request.version() != recipe.getVersion()) {
            throw new RecipeChangedException(RecipeResponse.from(recipe));
        }
        apply(recipe, request);
        return repository.save(recipe);
    }

    /** Whether the recipe already is what the request asks for. */
    private static boolean holds(MyRecipe recipe, RecipeRequest request) {
        MyRecipe wanted = new MyRecipe();
        apply(wanted, request);
        return recipe.getInstruction() == null
                && wanted.getTitle().equals(recipe.getTitle())
                && Objects.equals(wanted.getCategory(), recipe.getCategory())
                && Objects.equals(wanted.getImageAddress(), recipe.getImageAddress())
                && wanted.getIngredientLines().equals(recipe.getIngredientLines())
                && wanted.getSteps().equals(recipe.getSteps());
    }

    private static void apply(MyRecipe recipe, RecipeRequest request) {
        recipe.setTitle(request.title().strip());
        recipe.setCategory(blankToNull(request.category()));
        recipe.setImageAddress(blankToNull(request.imageAddress()));
        recipe.setInstruction(null);
        recipe.getIngredientLines().clear();
        request.ingredients().forEach(i ->
                recipe.getIngredientLines().add(new IngredientLine(i.name().strip(), blankToNull(i.measure()))));
        recipe.getSteps().clear();
        request.steps().forEach(step -> recipe.getSteps().add(step.strip()));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
