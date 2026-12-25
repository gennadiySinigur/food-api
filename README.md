# Food API

[![CI](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml/badge.svg)](https://github.com/gennadiySinigur/food-api/actions/workflows/ci.yml)

A REST API for storing recipes, built with Spring Boot. It is the backend for [food-app-angular](https://github.com/gennadiySinigur/food-app-angular).

## Stack

Java 25, Spring Boot 4.2, Spring Security (OAuth2 resource server, Auth0), Bean Validation, Spring Data JPA (Hibernate), Flyway, PostgreSQL, Lombok, Maven

## Getting started

You need JDK 25, and Docker or a local PostgreSQL server.

1. Start PostgreSQL. The API expects it on port 5432:

   ```bash
   docker run -d --name food-db \
     -e POSTGRES_PASSWORD=postgres \
     -e POSTGRES_DB=food_app_database \
     -p 5432:5432 postgres:18
   ```

2. Start the API:

   ```bash
   git clone https://github.com/gennadiySinigur/food-api.git
   cd food-api
   ./mvnw spring-boot:run
   ```

The API runs on http://localhost:8080. Flyway creates the tables on the first start.

### Tests

The tests start their own PostgreSQL 18 container and use fake tokens. They need Docker running, but not your local database or Auth0.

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

Every request to `/api/**` except `GET /api/health` needs an Auth0 access token in `Authorization: Bearer <token>`. The API checks the token's signature (keys from the tenant's JWKS), issuer, expiry and audience. Without a valid token it answers 401, see [Errors](#errors).

In Auth0, create an API (Applications → APIs) whose identifier equals `AUTH0_AUDIENCE`. The frontend asks for tokens with that audience.

## Deploy for free

The API runs as a Docker image, so any host that builds from a `Dockerfile` works. One free setup:

1. **Database, [Neon](https://neon.com):** create a project and copy its connection details. Use them as `DB_URL=jdbc:postgresql://<host>/<database>?sslmode=require`, `DB_USERNAME` and `DB_PASSWORD`. Flyway creates the tables on the first start.
2. **API, [Render](https://render.com):** create a Web Service from this repository with the Docker runtime and the Free instance type, then add the three `DB_*` variables. Render sets `PORT` itself.
3. **Frontend:** deploy [food-app-angular](https://github.com/gennadiySinigur/food-app-angular) and point its `/api` rewrite at the Render URL. The browser then calls the API on the frontend's own domain, so CORS settings are not needed. To call the API directly from another origin, add that origin to `CORS_ALLOWED_ORIGINS`.

A free Render service stops after 15 minutes without requests, and the first request after that waits about a minute while it starts again.

## Database schema

Flyway owns the schema. At startup it runs the scripts in `src/main/resources/db/migration` that the database has not had yet, and records them in the `flyway_schema_history` table. Hibernate changes nothing; it only checks that the tables and columns the entities need are there, and the app does not start if they are not.

To change the schema, add a script with the next number, such as `V2__add_servings.sql`, and change the entity in the same commit. Never edit a script that has already run somewhere: Flyway compares checksums and refuses to start.

During a deploy the old version still runs on the new schema for a while, and a rollback puts it back there. So first add what the new code needs, and remove what the old code used only in a later release.

`V1__baseline.sql` is the schema Hibernate had built before Flyway. A database from that time has tables but no history, so Flyway marks it as version 1 without running the script.

## Endpoints

The base path is `/api/v1/my-recipes`. Recipes are personal: each user sees and changes only their own. Someone else's recipe answers 404, as if it did not exist.

| Method | Path | Action | Success | Unknown or not yours |
| --- | --- | --- | --- | --- |
| GET | (base path) | List your recipes, newest first, [up to 200 at a time](#the-list) | 200 | |
| GET | `/{id}` | Get one recipe | 200 | 404 |
| POST | (base path) | Create a recipe | 201 with `Location`; for a [repeat](#creating-safely) 200 or 409 | |
| PUT | `/{id}` | Replace a recipe, with the `version` you started from | 200, or 409 if it has changed | 404 |
| DELETE | `/{id}` | Delete a recipe | 204 | 404 |

`GET /api/health` answers 204 without a token and without touching the database. The frontend calls it when the site opens, to start a sleeping server early.

Within v1, fields and parameters are only added. The site and the API are released separately, and an open tab keeps the code it was loaded with, so anything else needs a new version.

[openapi.yaml](openapi.yaml) describes the same in OpenAPI 3.1, for tools and to the last field. See [The contract](#the-contract).

### The fields of a recipe

| Field | Required | Limit |
| --- | --- | --- |
| `title` | yes | 200 characters |
| `category` | no | 60 characters |
| `imageAddress` | no | 2048 characters, an http(s) link |
| `ingredients` | yes | 1 to 100 |
| `ingredients[].name` | yes | 200 characters |
| `ingredients[].measure` | no | 100 characters |
| `steps` | yes | 1 to 100, each up to 4000 characters |
| `version` | in a PUT, and in a POST with an `Idempotency-Key` | see [Edits from two places](#edits-from-two-places) |

Spaces around a text are removed, and a text of only spaces counts as empty.

- **`category` is any text**, but use the English name of a [TheMealDB](https://www.themealdb.com) category, such as `Breakfast`. The site translates those and shows other names as they are.
- **Fields with other names are ignored** without an error. So check the spelling: a typo in the name of an optional field clears that field in a PUT. A typo in `version` counts as no version and answers 400.

### The list

`GET /api/v1/my-recipes` answers only what a list of recipes shows. For ingredients, steps, dates and `version`, get the recipe by its id.

```json
{
  "items": [{ "id": "...", "title": "Omelette", "category": "Breakfast", "imageAddress": "https://example.com/omelette.jpg" }],
  "nextCursor": null
}
```

One answer holds up to 200 recipes. If there are more, `nextCursor` is a text: send it as `?cursor=` to get the next ones, and go on until it is `null`. The site does so and shows the whole list, because its search looks through all titles. A client that stops earlier should tell the user that there is more.

The cursor marks a place in the list, so recipes added or deleted between two requests don't make others repeat or go missing. What is inside it may change. Any other text answers 400 with `cursor_invalid`.

### Edits from two places

Every recipe has a `version`: 0 when it is created, one more after each change. Send the version you started from in the body of a PUT; without it the answer is 400 with `version_required`. If the recipe has changed since, nothing is saved and the answer is 409 with the stored recipe in `current`:

```json
{ "status": 409, "code": "recipe_changed", "title": "Conflict", "detail": "...", "current": { "id": "...", "title": "...", "version": 3 } }
```

To save anyway, repeat the PUT with the version from `current`.

- **A repeat is not a conflict.** If the stored recipe already is what the PUT asks for, the answer is 200 and nothing changes. So a client that lost the first answer can send the same PUT again.
- **A POST repeated with the same `Idempotency-Key`** updates the recipe it created and follows the same rules, see [Creating safely](#creating-safely).
- **DELETE** takes no version and deletes the recipe even if it has changed.

The version is in the body and not in `ETag` and `If-Match`, because proxies may rewrite an `ETag` when they compress an answer.

### Creating safely

A client that may repeat a POST, say after a timeout, sends an `Idempotency-Key` header with it and the same key with every repeat. Then there is one recipe however often the request arrives. Make a new key for each new recipe, for example a random UUID: 8 to 64 Latin letters, digits and hyphens. A key of another form answers 400 and nothing is saved.

Send `"version": 0` with a new recipe, and in a repeat too until an answer tells you another version. With the header the version is required, because a repeat is an edit.

| The POST | Answer |
| --- | --- |
| The first with this key | 201, the recipe is created |
| A repeat | 200, the recipe now holds what the repeat sent |
| A repeat after the recipe was edited | 409 with the stored recipe in `current`, unless it already is what the repeat sent |
| Two at once with the same recipe | 201 for one, 200 for the other |
| Two at once with different recipes | 201 for one. 409 for the other with the stored recipe in `current` |

After the last one, nothing of the refused request is saved, because the API can't tell which of the two you sent later. To save it, repeat the POST with the version from `current`.

Without the header every POST makes a new recipe.

### Errors

Every error is `application/problem+json` ([RFC 9457](https://www.rfc-editor.org/rfc/rfc9457)) with a `code` that says what happened:

```json
{
  "status": 400,
  "code": "recipe_invalid",
  "title": "Bad Request",
  "detail": "The recipe is not valid.",
  "violations": [
    { "field": "ingredients", "code": "size", "max": 100 },
    { "field": "steps[0]", "code": "required" }
  ]
}
```

| Status | `code` | What it means | What to do |
| --- | --- | --- | --- |
| 400 | `recipe_invalid` | The fields in `violations` are wrong | Correct them |
| 400 | `body_unreadable` | The body is not JSON of the right shape | Fix the client |
| 400 | `version_required` | A PUT, or a POST with an `Idempotency-Key`, has no `version`, see [Edits from two places](#edits-from-two-places) | Fix the client |
| 400 | `idempotency_key_invalid` | The `Idempotency-Key` has the wrong form, see [Creating safely](#creating-safely) | Fix the client |
| 400 | `cursor_invalid` | The `cursor` is not from an earlier answer, see [The list](#the-list) | Start the list again |
| 401 | `unauthorized` | No token, or it is no longer valid. `WWW-Authenticate` says why | Log in again |
| 404 | `recipe_not_found` | No such recipe, or not yours | Treat it as deleted |
| 409 | `recipe_changed` | The recipe has changed or was created at the same moment with other content, see [Edits from two places](#edits-from-two-places) | Choose a version |
| 500 | `internal_server_error` | The API failed | Try again |

Any other error has its HTTP status as the `code`: `not_found` for an unknown path, `method_not_allowed`, `not_acceptable`, `unsupported_media_type`, `bad_request`.

A violation's `field` is a path in the request, such as `title` or `ingredients[2].name`. Its `code` is `required`, `size` (with the largest size allowed in `max`) or `pattern`.

Decide by `code`, and expect new ones. `title` and `detail` are for developers and may change; the text for the user is up to the client.

### Example

```bash
curl -X POST http://localhost:8080/api/v1/my-recipes \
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

The response is the saved recipe with a generated UUID, `createdDate`, `lastUpdatedDate` and `version`. Its address is in `Location`, without a host. Ingredients and steps come back in the order they were sent.

### Dates

`createdDate` and `lastUpdatedDate` are moments in UTC, in ISO 8601 with `Z` at the end and up to six digits of a second:

```json
{ "createdDate": "2026-12-24T14:05:11.482913Z", "lastUpdatedDate": "2026-12-24T14:05:11.482913Z" }
```

A client shows them in the user's own time zone; in JavaScript `new Date(createdDate)` reads the format. The API sets both dates itself and ignores them in a request.

The database columns have no zone and hold UTC, whatever zone the server runs in.

### The old addresses

Before v1 the base path was `/api/my-recipes`. It still works, for tabs that were opened before the site moved to v1, and will be removed later. It works on the same recipes and differs in two ways:

- **The list is a bare array** with every recipe, however many there are.
- **`version` is optional.** A PUT without it, or a repeat of a POST, replaces the recipe whatever happened to it.

The even older paths `/add`, `/{id}/update` and `/{id}/delete` under it work too. All of them are marked `deprecated` in `openapi.yaml`.

## The contract

[openapi.yaml](openapi.yaml) is what the API promises: paths, fields, limits and errors. It is generated from the code, so don't edit it by hand. When the code and the file differ, `./mvnw verify` rewrites the file and fails, and CI fails too and shows the difference. So a changed path, field or limit shows in the pull request, or CI is red.

When you change the API:

1. Run `./mvnw verify`. It fails once and rewrites `openapi.yaml`.
2. Read `git diff openapi.yaml`. Would it break a client that is already out there?
3. If the change is meant, commit the file with the code.

Paths, types and limits come from the controllers and records through [springdoc](https://springdoc.org). What they can't tell, such as the errors and the meaning of a field, is written by hand in `src/test/resources/openapi-notes.yaml`, so describe a new error there. The tests compare the answers they get with the file, and an answer that it doesn't describe fails them. An answer that no test asks for is not checked.

springdoc is only in the tests. The deployed API doesn't contain it and doesn't serve the file.

## Project structure

```
src/main/java/com/gennadiysinigur/foodapi/
  configs/        CORS settings (origins from CORS_ALLOWED_ORIGINS)
  security/       token check: issuer, audience, signature; the 401 answer
  controllers/    REST endpoints
  web/            request and response bodies, the error format and its codes
  services/       recipe logic, always scoped to the owner
  repositories/   Spring Data repository
  models/         MyRecipe entity with ordered ingredient lines and steps
src/main/resources/db/migration/
                  Flyway scripts that build the schema
src/test/resources/openapi-notes.yaml
                  what openapi.yaml says beyond the code
openapi.yaml      the contract, generated from the code
```

## Notes on existing data

Recipes from before steps were a list keep their method as free text in `instruction`. The API shows it as steps, split by line.

Before the dates had a zone, the API stored them in the zone of the server. The deployed servers have always run in UTC, so their dates are right. In a local database from that time the dates of old recipes are off by your computer's offset from UTC.
