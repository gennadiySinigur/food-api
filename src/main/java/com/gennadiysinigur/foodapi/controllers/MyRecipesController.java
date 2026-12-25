package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.services.MyRecipeService;
import com.gennadiysinigur.foodapi.services.SafeCreate;
import com.gennadiysinigur.foodapi.web.RecipeNotFoundException;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import com.gennadiysinigur.foodapi.web.RecipeResponse;
import com.gennadiysinigur.foodapi.web.RecipeSummary;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.UUID;

/**
 * The addresses from before {@link MyRecipesV1Controller}, for tabs that were
 * opened before the site moved there. They differ in two ways: the list is a
 * bare array with every recipe, and a change without a version is accepted.
 *
 * The even older paths (/add, /{id}/update, /{id}/delete) still work too.
 */
@RestController
@RequestMapping("/api/my-recipes")
public class MyRecipesController {
    private final MyRecipeService service;
    private final SafeCreate safeCreate;

    public MyRecipesController(MyRecipeService service, SafeCreate safeCreate) {
        this.service = service;
        this.safeCreate = safeCreate;
    }

    @GetMapping
    public List<RecipeSummary> list(@AuthenticationPrincipal Jwt user) {
        return service.list(user.getSubject());
    }

    @GetMapping("/{id}")
    public RecipeResponse get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return service.get(user.getSubject(), id)
                .map(RecipeResponse::from)
                .orElseThrow(RecipeNotFoundException::new);
    }

    /** See {@link SafeCreate} for a request with an Idempotency-Key. */
    @PostMapping({"", "/add"})
    public ResponseEntity<RecipeResponse> create(
            @AuthenticationPrincipal Jwt user,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RecipeRequest request
    ) {
        SafeCreate.Result result = safeCreate.create(user.getSubject(), idempotencyKey, request);
        RecipeResponse recipe = RecipeResponse.from(result.recipe());
        if (!result.created()) {
            return ResponseEntity.ok(recipe);
        }
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/api/my-recipes/{id}").buildAndExpand(recipe.id()).toUri())
                .body(recipe);
    }

    /**
     * Replaces the recipe. An edit made from an outdated version answers 409
     * with the stored recipe in {@code current}, unless the stored recipe
     * already is what the edit asks for: then it is a repeat whose first
     * answer was lost. An edit without a version always replaces.
     */
    @PutMapping({"/{id}", "/{id}/update"})
    public RecipeResponse update(
            @AuthenticationPrincipal Jwt user,
            @PathVariable UUID id,
            @Valid @RequestBody RecipeRequest request
    ) {
        return service.update(user.getSubject(), id, request)
                .map(RecipeResponse::from)
                .orElseThrow(RecipeNotFoundException::new);
    }

    @DeleteMapping({"/{id}", "/{id}/delete"})
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        if (!service.delete(user.getSubject(), id)) {
            throw new RecipeNotFoundException();
        }
    }
}
