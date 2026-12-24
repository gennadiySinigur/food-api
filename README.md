# Food API

[![CI](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml/badge.svg)](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml)

A REST API for storing recipes, built with Spring Boot. It is the backend for [food-app-angular](https://github.com/gennadiySinigur/food-app-angular).

## Stack

Java 19, Spring Boot 3.0, Spring Security (OAuth2 resource server, Auth0), Bean Validation, Spring Data JPA (Hibernate), PostgreSQL, Lombok, Maven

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

The tests use an in-memory H2 database and fake tokens, so they need neither PostgreSQL nor Auth0.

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
| `AUTH0_ISSUER` | `https://dev-cr3yhps5x3dkfvni.us.auth0.com/` | Auth0 tenant that issues the tokens |
| `AUTH0_AUDIENCE` | `https://food-api` | Identifier of the Auth0 API that tokens must be issued for |

### Auth0

Every request to `/api/**` needs an Auth0 access token in `Authorization: Bearer <token>`. The API checks the token's signature (keys from the tenant's JWKS), issuer, expiry and audience. Without a valid token it answers 401.

In Auth0, create an API (Applications → APIs) whose identifier equals `AUTH0_AUDIENCE`. The frontend asks for tokens with that audience.

## Deploy for free

The API runs as a Docker image, so any host that builds from a `Dockerfile` works. One free setup:

1. **Database, [Neon](https://neon.com):** create a project and copy its connection details. Use them as `DB_URL=jdbc:postgresql://<host>/<database>?sslmode=require`, `DB_USERNAME` and `DB_PASSWORD`. Hibernate creates the tables on the first start.
2. **API, [Render](https://render.com):** create a Web Service from this repository with the Docker runtime and the Free instance type, then add the three `DB_*` variables. Render sets `PORT` itself.
3. **Frontend:** deploy [food-app-angular](https://github.com/gennadiySinigur/food-app-angular) and point its `/api` rewrite at the Render URL. The browser then calls the API on the frontend's own domain, so CORS settings are not needed. To call the API directly from another origin, add that origin to `CORS_ALLOWED_ORIGINS`.

A free Render service stops after 15 minutes without requests, and the first request after that waits about a minute while it starts again.

## Endpoints

The base path is `/api/my-recipes`. Recipes are personal: each user sees and changes only their own. Someone else's recipe answers 404, as if it did not exist.

| Method | Path | Action | Success | Unknown or not yours |
| --- | --- | --- | --- | --- |
| GET | (base path) | List your recipes, newest first | 200 | |
| GET | `/{id}` | Get one recipe | 200 | 404 |
| POST | (base path) | Create a recipe | 201 with `Location` | |
| PUT | `/{id}` | Replace a recipe | 200 | 404 |
| DELETE | `/{id}` | Delete a recipe | 204 | 404 |

The old paths `/add`, `/{id}/update` and `/{id}/delete` still work.

A recipe needs a title, at least one ingredient and at least one step. `imageAddress` must be an http(s) link. An invalid body answers 400 with one message per field in `errors`.

### Example

```bash
curl -X POST http://localhost:8080/api/my-recipes \
  -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{
    "title": "Omelette",
    "category": "Breakfast",
    "imageAddress": "https://example.com/omelette.jpg",
    "ingredients": [
      { "name": "Eggs", "measure": "3" },
      { "name": "Butter", "measure": "1 tbsp" }
    ],
    "steps": ["Whisk the eggs.", "Pour into a hot pan.", "Fold."]
  }'
```

The response is the saved recipe with a generated UUID, `createdDate` and `lastUpdatedDate`. Ingredients and steps come back in the order they were sent.

## Project structure

```
src/main/java/com/gennadiysinigur/foodapi/
  configs/        CORS settings (origins from CORS_ALLOWED_ORIGINS)
  security/       token check: issuer, audience, signature
  controllers/    REST endpoints
  web/            request and response bodies, error format
  services/       recipe logic, always scoped to the owner
  repositories/   Spring Data repository
  models/         MyRecipe entity with ordered ingredient lines and steps
```

## Notes on existing data

- Recipes saved before owners existed have no owner, so no user sees them.
- Their ingredients stay in the old `ingredient` and `my_recipe_ingredients` tables, which the app no longer reads. Nothing is deleted.
- Their free-text `instruction` is shown as steps, split by line.
