package com.gennadiysinigur.foodapi.repositories;

import com.gennadiysinigur.foodapi.models.MyRecipe;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MyRecipeRepository extends JpaRepository<MyRecipe, UUID> {
    List<MyRecipe> findAllByOwnerIdOrderByCreatedDateDesc(String ownerId);

    Optional<MyRecipe> findByIdAndOwnerId(UUID id, String ownerId);

    Optional<MyRecipe> findByOwnerIdAndRequestKey(String ownerId, String requestKey);
}
