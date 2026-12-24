package com.gennadiysinigur.foodapi.models;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One ingredient line of a recipe. Stored in order with the recipe. */
@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class IngredientLine {
    @Column(nullable = false, length = 200)
    private String name;

    @Column(length = 100)
    private String measure;
}
