# Food API

[![CI](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml/badge.svg)](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml)

A REST API for storing recipes, built with Spring Boot. It is the backend for [food-app-angular](https://github.com/gennadiySinigur/food-app-angular).

## Stack

Java 19, Spring Boot 3.0, Spring Data JPA (Hibernate), MySQL, Lombok, Maven

## Getting started

You need JDK 19 or 21, and Docker or a local MySQL server.

1. Start MySQL. The API expects it on port 8889:

   ```bash
   docker run -d --name food-db \
     -e MYSQL_ROOT_PASSWORD=root \
     -e MYSQL_DATABASE=food_app_database \
     -p 8889:3306 mysql:8
   ```

2. Start the API:

   ```bash
   git clone https://github.com/gennadiySinigur/food-api.git
   cd food-api
   ./mvnw spring-boot:run
   ```

The API runs on http://localhost:8080. Hibernate creates the tables on the first start.

### Tests

The tests need the MySQL container from step 1.

```bash
./mvnw verify
```

### Configuration

Connection settings are in `src/main/resources/application.properties`. Set the `MYSQL_HOST` environment variable to use a database on another host. The default credentials are for local development only.

## Endpoints

The base path is `/api/my-recipes`.

| Method | Path | Action | Unknown id |
| --- | --- | --- | --- |
| GET | (base path) | List all recipes | |
| GET | `/{id}` | Get one recipe | 404 |
| POST | `/add` | Create a recipe | |
| PUT | `/{id}/update` | Replace a recipe's fields and ingredients | 404 |
| DELETE | `/{id}/delete` | Delete a recipe and return it | 200, empty body |

Successful requests return 200.

### Example

```bash
curl -X POST http://localhost:8080/api/my-recipes/add \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Omelette",
    "category": "breakfast",
    "imageAddress": "https://example.com/omelette.jpg",
    "instruction": "Whisk the eggs, pour into a hot pan, fold.",
    "ingredients": [
      { "name": "Eggs", "measure": "3" },
      { "name": "Butter", "measure": "1 tbsp" }
    ]
  }'
```

The response is the saved recipe with a generated UUID, `createdDate` and `lastUpdatedDate`.

## Project structure

```
src/main/java/com/gennadiysinigur/foodapi/
  configs/        CORS settings (allows http://localhost:4200)
  controllers/    REST endpoints
  services/       recipe logic
  repositories/   Spring Data repository
  models/         MyRecipe and Ingredient entities, linked many-to-many
```

## Current limitations

- There is no authentication, so every client sees and can change all recipes.
- Request bodies are not validated.
