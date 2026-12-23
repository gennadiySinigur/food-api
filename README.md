# Food API

[![CI](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml/badge.svg)](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml)

A REST API for storing recipes, built with Spring Boot. It is the backend for [food-app-angular](https://github.com/gennadiySinigur/food-app-angular).

## Stack

Java 19, Spring Boot 3.0, Spring Data JPA (Hibernate), PostgreSQL, Lombok, Maven

## Getting started

You need JDK 19 or 21, and Docker or a local PostgreSQL server.

1. Start PostgreSQL. The API expects it on port 5432:

   ```bash
   docker run -d --name food-db \
     -e POSTGRES_PASSWORD=postgres \
     -e POSTGRES_DB=food_app_database \
     -p 5432:5432 postgres:16
   ```

2. Start the API:

   ```bash
   git clone https://github.com/gennadiySinigur/food-api.git
   cd food-api
   ./mvnw spring-boot:run
   ```

The API runs on http://localhost:8080. Hibernate creates the tables on the first start.

### Tests

The tests need the PostgreSQL container from step 1.

```bash
./mvnw verify
```

### Configuration

Settings are in `src/main/resources/application.properties`. Each one reads an environment variable and falls back to a local development default.

| Variable | Default | Meaning |
| --- | --- | --- |
| `DB_URL` | `jdbc:postgresql://localhost:5432/food_app_database` | JDBC URL of the database |
| `DB_USERNAME` | `postgres` | Database user |
| `DB_PASSWORD` | `postgres` | Database password |
| `PORT` | `8080` | HTTP port |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:4200` | Comma-separated origins allowed to call the API directly |

## Deploy for free

The API runs as a Docker image, so any host that builds from a `Dockerfile` works. One free setup:

1. **Database, [Neon](https://neon.com):** create a project and copy its connection details. Use them as `DB_URL=jdbc:postgresql://<host>/<database>?sslmode=require`, `DB_USERNAME` and `DB_PASSWORD`. Hibernate creates the tables on the first start.
2. **API, [Render](https://render.com):** create a Web Service from this repository with the Docker runtime and the Free instance type, then add the three `DB_*` variables. Render sets `PORT` itself.
3. **Frontend:** deploy [food-app-angular](https://github.com/gennadiySinigur/food-app-angular) and point its `/api` rewrite at the Render URL. The browser then calls the API on the frontend's own domain, so CORS settings are not needed. To call the API directly from another origin, add that origin to `CORS_ALLOWED_ORIGINS`.

A free Render service stops after 15 minutes without requests, and the first request after that waits about a minute while it starts again.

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
  configs/        CORS settings (origins from CORS_ALLOWED_ORIGINS)
  controllers/    REST endpoints
  services/       recipe logic
  repositories/   Spring Data repository
  models/         MyRecipe and Ingredient entities, linked many-to-many
```

## Current limitations

- There is no authentication, so every client sees and can change all recipes.
- Request bodies are not validated.
