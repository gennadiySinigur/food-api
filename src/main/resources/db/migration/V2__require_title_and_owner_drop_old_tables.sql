-- Every recipe has a title and an owner, and the tables of the first app version go away.
-- Flyway runs this script in one transaction: if any step fails, nothing changes.

-- Fails if a recipe without a title or an owner exists.
ALTER TABLE my_recipe
    ALTER COLUMN title SET NOT NULL,
    ALTER COLUMN owner_id SET NOT NULL;

-- Dropping deletes for good, so stop if an old table holds anything.
LOCK TABLE ingredient_recipes, my_recipe_ingredients, ingredient IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN
    IF EXISTS (SELECT FROM ingredient_recipes)
        OR EXISTS (SELECT FROM my_recipe_ingredients)
        OR EXISTS (SELECT FROM ingredient)
    THEN
        RAISE EXCEPTION 'ingredient, my_recipe_ingredients or ingredient_recipes is not empty. Move or delete its rows first.';
    END IF;
END
$$;

DROP TABLE ingredient_recipes;
DROP TABLE my_recipe_ingredients;
DROP TABLE ingredient;
