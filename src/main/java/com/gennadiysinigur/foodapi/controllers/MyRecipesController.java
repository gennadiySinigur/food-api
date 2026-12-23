package com.gennadiysinigur.foodapi.controllers;

import com.gennadiysinigur.foodapi.services.MyRecipeService;
import com.gennadiysinigur.foodapi.web.RecipeRequest;
import com.gennadiysinigur.foodapi.web.RecipeResponse;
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
    public List<RecipeResponse> list(@AuthenticationPrincipal Jwt user) {
        return service.list(user.getSubject()).stream().map(RecipeResponse::from).toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<RecipeResponse> get(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return service.get(user.getSubject(), id)
                .map(RecipeResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping({"", "/add"})
    public ResponseEntity<RecipeResponse> create(
            @AuthenticationPrincipal Jwt user,
            @Valid @RequestBody RecipeRequest request
    ) {
        RecipeResponse created = RecipeResponse.from(service.create(user.getSubject(), request));
        return ResponseEntity
                .created(ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/api/my-recipes/{id}").buildAndExpand(created.id()).toUri())
                .body(created);
    }

    @PutMapping({"/{id}", "/{id}/update"})
    public ResponseEntity<RecipeResponse> update(
            @AuthenticationPrincipal Jwt user,
            @PathVariable UUID id,
            @Valid @RequestBody RecipeRequest request
    ) {
        return service.update(user.getSubject(), id, request)
                .map(RecipeResponse::from)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping({"/{id}", "/{id}/delete"})
    public ResponseEntity<Void> delete(@AuthenticationPrincipal Jwt user, @PathVariable UUID id) {
        return service.delete(user.getSubject(), id)
                ? ResponseEntity.status(HttpStatus.NO_CONTENT).build()
                : ResponseEntity.notFound().build();
    }
}
