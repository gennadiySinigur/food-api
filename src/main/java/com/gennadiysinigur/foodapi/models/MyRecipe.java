package com.gennadiysinigur.foodapi.models;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A recipe that belongs to one user. Ingredients and steps keep the order
 * they were entered in.
 */
@Entity
@Table(
        indexes = @Index(name = "idx_my_recipe_owner", columnList = "ownerId"),
        uniqueConstraints = @UniqueConstraint(
                name = "uk_my_recipe_owner_request", columnNames = {"ownerId", "requestKey"}))
@Getter
@Setter
@NoArgsConstructor
public class MyRecipe {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false, columnDefinition = "VARCHAR(36)")
    @JdbcTypeCode(SqlTypes.VARCHAR)
    private UUID id;

    /** Auth0 user id (the token's "sub"). */
    @Column(nullable = false, length = 128)
    private String ownerId;

    /**
     * The Idempotency-Key the recipe was created with, if any. A repeated
     * create with the same key returns this recipe instead of a copy.
     */
    @Column(length = 64)
    private String requestKey;

    @Column(nullable = false)
    private String title;

    private String category;

    @Column(columnDefinition = "text")
    private String imageAddress;

    /** Free-text method from before steps were a list. Read only as a fallback. */
    @Column(columnDefinition = "text")
    private String instruction;

    @ElementCollection
    @CollectionTable(name = "my_recipe_ingredient_line", joinColumns = @JoinColumn(name = "my_recipe_id"))
    @OrderColumn(name = "position")
    private List<IngredientLine> ingredientLines = new ArrayList<>();

    @ElementCollection
    @CollectionTable(name = "my_recipe_step", joinColumns = @JoinColumn(name = "my_recipe_id"))
    @OrderColumn(name = "position")
    @Column(name = "text", columnDefinition = "text", nullable = false)
    private List<String> steps = new ArrayList<>();

    /** The column has no zone and holds UTC (hibernate.jdbc.time_zone). So does the next one. */
    @CreationTimestamp
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant createdDate;

    @UpdateTimestamp
    @JdbcTypeCode(SqlTypes.TIMESTAMP)
    private Instant lastUpdatedDate;

    /** 0 when created, raised by Hibernate with every change, ingredients and steps included. */
    @Version
    @Column(nullable = false)
    private long version;
}
