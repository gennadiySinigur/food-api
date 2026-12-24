package com.gennadiysinigur.foodapi.repositories;

import com.gennadiysinigur.foodapi.models.MyRecipe;
import com.gennadiysinigur.foodapi.web.RecipeSummary;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MyRecipeRepository extends JpaRepository<MyRecipe, UUID> {
    List<RecipeSummary> findAllByOwnerIdOrderByCreatedDateDesc(String ownerId);

    Optional<MyRecipe> findByIdAndOwnerId(UUID id, String ownerId);

    Optional<MyRecipe> findByOwnerIdAndRequestKey(String ownerId, String requestKey);

    /** For changing the recipe: other changes of it wait until this transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MyRecipe> findLockedByIdAndOwnerId(UUID id, String ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MyRecipe> findLockedByOwnerIdAndRequestKey(String ownerId, String requestKey);
}
