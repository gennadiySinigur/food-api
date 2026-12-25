package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.models.MyRecipe;
import com.gennadiysinigur.foodapi.services.MyRecipeService;
import com.gennadiysinigur.foodapi.web.IdempotencyKeyInvalidException;
import com.gennadiysinigur.foodapi.web.RecipeNotFoundException;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import com.gennadiysinigur.foodapi.web.RecipeResponse;
import com.gennadiysinigur.foodapi.web.RecipeSummary;
import jakarta.validation.Valid;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * The signed-in user's own recipes. Every request needs an Auth0 access token;
 * the owner is the token's subject.
 *
 * The old paths (/add, /{id}/update, /{id}/delete) still work.
 */
@RestController
@RequestMapping("/api/my-recipes")
public class MyRecipesController {
    private final MyRecipeService service;

    public MyRecipesController(MyRecipeService service) {
        this.service = service;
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

    /**
     * A client that may retry (say, after a timeout while the server was
     * waking up) sends the same Idempotency-Key each time; the first request
     * creates the recipe, and a repeat updates that recipe with what it sent
     * and returns it with 200 instead of making a copy. If the repeat carries
     * a version (0 is the recipe as created), a recipe edited elsewhere since
     * is not overwritten, see {@link #update}.
     *
     * When two requests with one key arrive at once, neither is the later one.
     * One creates the recipe; the other gets 200 if it sent the same, and
     * otherwise 409 with the stored recipe, as nothing of it was saved.
     */
    @PostMapping({"", "/add"})
    public ResponseEntity<RecipeResponse> create(
            @AuthenticationPrincipal Jwt user,
            @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RecipeRequest request
    ) {
        String owner = user.getSubject();
        String key = validKey(idempotencyKey);
        // The user may have edited the form before retrying: keep what they sent last.
        Optional<MyRecipe> earlier = service.updateCreated(owner, key, request);
        if (earlier.isPresent()) {
            return ResponseEntity.ok(RecipeResponse.from(earlier.get()));
        }
        MyRecipe recipe;
        try {
            recipe = service.create(owner, request, key);
        } catch (DataIntegrityViolationException race) {
            // The same key arrived twice at once; the other request won.
            return service.findCreatedAtOnce(owner, key, request)
                    .map(RecipeResponse::from)
                    .map(ResponseEntity::ok)
                    .orElseThrow(() -> race);
        }
        RecipeResponse created = RecipeResponse.from(recipe);
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/api/my-recipes/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    /** Keys are short opaque tokens such as UUIDs. A request may have none. */
    private static String validKey(String key) {
        if (key != null && !KEY.matcher(key).matches()) {
            throw new IdempotencyKeyInvalidException();
        }
        return key;
    }

    private static final Pattern KEY = Pattern.compile("[A-Za-z0-9-]{8,64}");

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
