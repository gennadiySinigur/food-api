-- The schema as Hibernate had built it by the time Flyway took over.
-- An empty database gets it from this script. A database that already has these
-- tables is marked as being at version 1, and the script is not run there.

CREATE TABLE my_recipe (
    id                varchar(36) NOT NULL PRIMARY KEY,
    category          varchar(255),
    created_date      timestamp(6),
    image_address     text,
    instruction       text,
    last_updated_date timestamp(6),
    title             varchar(255),
    owner_id          varchar(128),
    request_key       varchar(64),
    CONSTRAINT uk_my_recipe_owner_request UNIQUE (owner_id, request_key)
);

CREATE INDEX idx_my_recipe_owner ON my_recipe (owner_id);

CREATE TABLE my_recipe_ingredient_line (
    my_recipe_id varchar(36)  NOT NULL,
    measure      varchar(100),
    name         varchar(200) NOT NULL,
    position     integer      NOT NULL,
    PRIMARY KEY (my_recipe_id, position),
    CONSTRAINT fki5fcy6vxln74t7br56rsdr8k6 FOREIGN KEY (my_recipe_id) REFERENCES my_recipe
);

CREATE TABLE my_recipe_step (
    my_recipe_id varchar(36) NOT NULL,
    text         text        NOT NULL,
    position     integer     NOT NULL,
    PRIMARY KEY (my_recipe_id, position),
    CONSTRAINT fkr83fx5sufr48lq2f3q84ao6u0 FOREIGN KEY (my_recipe_id) REFERENCES my_recipe
);

-- Tables from the first version of the app. The app no longer reads them.

CREATE TABLE ingredient (
    id      varchar(36) NOT NULL PRIMARY KEY,
    measure varchar(255),
    name    varchar(255)
);

CREATE TABLE my_recipe_ingredients (
    my_recipe_id  varchar(36) NOT NULL,
    ingredient_id varchar(36) NOT NULL,
    PRIMARY KEY (my_recipe_id, ingredient_id),
    CONSTRAINT fkdngwny0xlqp6paovh3qccfos FOREIGN KEY (my_recipe_id) REFERENCES my_recipe,
    CONSTRAINT fknahw3s0grfimvbyenaumuiwd0 FOREIGN KEY (ingredient_id) REFERENCES ingredient
);

CREATE TABLE ingredient_recipes (
    ingredient_id varchar(36) NOT NULL,
    recipes_id    varchar(36) NOT NULL,
    PRIMARY KEY (ingredient_id, recipes_id),
    CONSTRAINT fkg0nr9opc6opsqlvl3rkfe36ea FOREIGN KEY (ingredient_id) REFERENCES ingredient,
    CONSTRAINT fklh8vtyukgfiesv7np0e4gy9wm FOREIGN KEY (recipes_id) REFERENCES my_recipe
);
