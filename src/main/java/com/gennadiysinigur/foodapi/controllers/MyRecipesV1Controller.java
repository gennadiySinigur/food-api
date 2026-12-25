package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.services.MyRecipeService;
import com.gennadiysinigur.foodapi.services.SafeCreate;
import com.gennadiysinigur.foodapi.web.ListCursor;
import com.gennadiysinigur.foodapi.web.RecipeList;
import com.gennadiysinigur.foodapi.web.RecipeNotFoundException;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import com.gennadiysinigur.foodapi.web.RecipeResponse;
import com.gennadiysinigur.foodapi.web.VersionRequiredException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.UUID;

/**
 * The signed-in user's own recipes. Every request needs an Auth0 access token;
 * the owner is the token's subject.
 *
 * Within v1 fields and parameters are only added: the site and the API are
 * released separately, and an open tab keeps the code it was loaded with.
 */
@RestController
@RequestMapping(MyRecipesV1Controller.PATH)
public class MyRecipesV1Controller {
    static final String PATH = "/api/v1/my-recipes";

    private final MyRecipeService service;
    private final SafeCreate safeCreate;

    public MyRecipesV1Controller(MyRecipeService service, SafeCreate safeCreate) {
        this.service = service;
        this.safeCreate = safeCreate;
    }

    /** An answer holds a limited number of recipes. The rest come with the cursor from the answer. */
    @GetMapping
    public RecipeList list(@AuthenticationPrincipal Jwt user, @RequestParam(required = false) String cursor) {
        return service.list(user.getSubject(), cursor == null ? null : ListCursor.parse(cursor));
    }

    @GetMapping("/{id}")
    public RecipeResponse get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return service.get(user.getSubject(), id)
                .map(RecipeResponse::from)
                .orElseThrow(RecipeNotFoundException::new);
    }

    /**
     * See {@link SafeCreate} for a request with an Idempotency-Key. It needs a version,
     * because a repeat of it is an edit. Without a key there is nothing to overwrite.
     */
    @PostMapping
    public ResponseEntity<RecipeResponse> create(
            @AuthenticationPrincipal Jwt user,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RecipeRequest request
    ) {
        if (idempotencyKey != null) {
            requireVersion(request);
        }
        SafeCreate.Result result = safeCreate.create(user.getSubject(), idempotencyKey, request);
        RecipeResponse recipe = RecipeResponse.from(result.recipe());
        // Without a host: behind the site's proxy the API doesn't know the address that the client used.
        return result.created()
                ? ResponseEntity.created(URI.create(PATH + "/" + recipe.id())).body(recipe)
                : ResponseEntity.ok(recipe);
    }

    /**
     * Replaces the recipe. An edit made from an outdated version answers 409
     * with the stored recipe in {@code current}, unless the stored recipe
     * already is what the edit asks for: then it is a repeat whose first
     * answer was lost.
     */
    @PutMapping("/{id}")
    public RecipeResponse update(
            @AuthenticationPrincipal Jwt user,
            @PathVariable UUID id,
            @Valid @RequestBody RecipeRequest request
    ) {
        requireVersion(request);
        return service.update(user.getSubject(), id, request)
                .map(RecipeResponse::from)
                .orElseThrow(RecipeNotFoundException::new);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        if (!service.delete(user.getSubject(), id)) {
            throw new RecipeNotFoundException();
        }
    }

    private static void requireVersion(RecipeRequest request) {
        if (request.version() == null) {
            throw new VersionRequiredException();
        }
    }
}
