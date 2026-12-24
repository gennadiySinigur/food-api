-- Counts the changes of a recipe, so that an edit made from an outdated copy can be refused.
-- The default fills existing rows and keeps the previous app version able to insert, so a rollback works.
-- PostgreSQL adds a column with a constant default without rewriting the table.
ALTER TABLE my_recipe ADD COLUMN version bigint NOT NULL DEFAULT 0;
