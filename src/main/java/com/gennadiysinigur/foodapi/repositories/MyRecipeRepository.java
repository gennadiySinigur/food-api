package com.gennadiysinigur.foodapi.repositories;

import com.gennadiysinigur.foodapi.models.MyRecipe;
import com.gennadiysinigur.foodapi.web.RecipeSummary;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MyRecipeRepository extends JpaRepository<MyRecipe, UUID> {
    List<RecipeSummary> findAllByOwnerIdOrderByCreatedDateDesc(String ownerId);

    /** The id decides between recipes of the same moment, so that the list has one order. */
    List<ListedRecipe> findByOwnerIdOrderByCreatedDateDescIdDesc(String ownerId, Limit limit);

    /** Goes on with the list above, after the recipe with this date and id. */
    @Query("""
            select new com.gennadiysinigur.foodapi.repositories.ListedRecipe(
                r.id, r.title, r.category, r.imageAddress, r.createdDate)
            from MyRecipe r
            where r.ownerId = :ownerId
                and (r.createdDate < :createdDate or r.createdDate = :createdDate and r.id < :id)
            order by r.createdDate desc, r.id desc
            """)
    List<ListedRecipe> findListedAfter(String ownerId, Instant createdDate, UUID id, Limit limit);

    Optional<MyRecipe> findByIdAndOwnerId(UUID id, String ownerId);

    Optional<MyRecipe> findByOwnerIdAndRequestKey(String ownerId, String requestKey);

    /** For changing the recipe: other changes of it wait until this transaction ends. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MyRecipe> findLockedByIdAndOwnerId(UUID id, String ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<MyRecipe> findLockedByOwnerIdAndRequestKey(String ownerId, String requestKey);
}
