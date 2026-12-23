package com.gennadiysinigur.foodapi.services;

import com.gennadiysinigur.foodapi.models.IngredientLine;
import com.gennadiysinigur.foodapi.models.MyRecipe;
import com.gennadiysinigur.foodapi.repositories.MyRecipeRepository;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Recipes are personal: every method takes the owner's id, and a recipe that
 * belongs to someone else behaves as if it did not exist.
 */
@Service
@Transactional
public class MyRecipeService {
    private final MyRecipeRepository repository;

    public MyRecipeService(MyRecipeRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<MyRecipe> list(String ownerId) {
        return repository.findAllByOwnerIdOrderByCreatedDateDesc(ownerId);
    }

    @Transactional(readOnly = true)
    public Optional<MyRecipe> get(String ownerId, UUID id) {
        return repository.findByIdAndOwnerId(id, ownerId);
    }

    public MyRecipe create(String ownerId, RecipeRequest request) {
        return create(ownerId, request, null);
    }

    /**
     * Creates the recipe, or, when this owner already created one with the
     * same request key, does nothing. Use {@link #findCreated} to read it.
     */
    public MyRecipe create(String ownerId, RecipeRequest request, String requestKey) {
        MyRecipe recipe = new MyRecipe();
        recipe.setOwnerId(ownerId);
        recipe.setRequestKey(requestKey);
        apply(recipe, request);
        return repository.saveAndFlush(recipe);
    }

    /** The recipe this owner created with the given request key, if any. */
    @Transactional(readOnly = true)
    public Optional<MyRecipe> findCreated(String ownerId, String requestKey) {
        return requestKey == null ? Optional.empty() : repository.findByOwnerIdAndRequestKey(ownerId, requestKey);
    }

    public Optional<MyRecipe> update(String ownerId, UUID id, RecipeRequest request) {
        return repository.findByIdAndOwnerId(id, ownerId).map(recipe -> {
            apply(recipe, request);
            return repository.save(recipe);
        });
    }

    /** @return false when there was no such recipe for this owner. */
    public boolean delete(String ownerId, UUID id) {
        return repository.findByIdAndOwnerId(id, ownerId)
                .map(recipe -> {
                    repository.delete(recipe);
                    return true;
                })
                .orElse(false);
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
