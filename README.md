# Media Ratings Platform (MRP)

Standalone REST backend for the SWEN1 Media Ratings Platform assignment. It is written in
**Java 21**, uses only the JDK HTTP server (`com.sun.net.httpserver.HttpServer`), plain JDBC and
**PostgreSQL 16 in Docker**. No web framework and no ORM are used.

**Repository:** <https://github.com/GodDragoner2010/swen>

## Prerequisites

- Java 21
- Maven 3.6+
- Docker with Docker Compose

## Quick start

```bash
# 1. Clone the repository
git clone https://github.com/GodDragoner2010/swen.git
cd swen

# 2. Start PostgreSQL in Docker
docker compose up -d

# 3. Build and run the unit tests
mvn clean package

# 4. Start the server (port 8080 by default)
java -jar target/mrp-server.jar
```

The server creates the schema on startup and listens on `http://localhost:8080/api`.
Check it with:

```bash
curl http://localhost:8080/api/health
# {"status":"ok"}
```

If port 5432 is already used on your machine, choose another host port:

```bash
MRP_DB_PORT=55432 docker compose up -d
MRP_DB_URL=jdbc:postgresql://localhost:55432/mrp java -jar target/mrp-server.jar
```

## Configuration

All settings are optional environment variables:

| Variable | Default | Purpose |
|---|---|---|
| `MRP_PORT` | `8080` | HTTP port |
| `MRP_DB_URL` | `jdbc:postgresql://localhost:5432/mrp` | JDBC URL |
| `MRP_DB_USER` | `mrp` | Database user |
| `MRP_DB_PASSWORD` | `mrp` | Database password |
| `MRP_TOKEN_TTL_MINUTES` | `1440` | Login token lifetime (24 h) |
| `MRP_DB_PORT` | `5432` | Host port used by `docker-compose.yml` |

The database schema is in `src/main/resources/schema.sql` and is applied idempotently at
startup (`CREATE TABLE IF NOT EXISTS`).

## Architecture

The code follows the layered structure from the course:

```
HTTP client
   |
   v
http/            ApiServer, Router, AuthFilter, controllers    (presentation)
   |
   v
service/         AuthService, MediaService, RatingService, FavoriteService,
                 RecommendationService, LeaderboardService, UserService   (business logic)
   |
   v
domain/          User, MediaEntry, Rating, Favorite, AuthToken, enums     (model)
   |
   v
persistence/     repository interfaces + JDBC implementations             (DAL)
   |
   v
PostgreSQL (Docker)
```

- Controllers only translate HTTP input/output and delegate to services.
- Services own validation, authorization and business rules; they depend on repository
  interfaces, never on JDBC.
- `AuthFilter` resolves the Bearer token once per request according to the route access level
  (`PUBLIC`, `OPTIONAL_AUTH`, `PROTECTED`).
- `Jdbc*Repository` classes use `PreparedStatement` exclusively (no string-concatenated SQL).
- `Database` provides connections and a thread-local transaction scope so a service can group
  several repository calls into one transaction.
- `MediaAssembler` builds the read DTOs and centralizes average-score, rating-count,
  favorite-count and comment-visibility rules.
- Passwords are hashed with PBKDF2-HMAC-SHA256 (salted, constant-time comparison). Login tokens
  are 256-bit random values stored in PostgreSQL with an expiry timestamp.

See [PROTOCOL.md](PROTOCOL.md) for the full design, class diagram, test strategy, SOLID examples
and time tracking.

## API

Base URL: `http://localhost:8080/api`. All request/response bodies are JSON.
Protected routes require `Authorization: Bearer <token>`.

| Method | Route | Auth | Description |
|---|---|---|---|
| GET | `/health` | public | Health check |
| POST | `/users/register` | public | Register a user |
| POST | `/users/login` | public | Log in and receive a token |
| GET | `/users/{userId}/profile` | yes | Profile with statistics |
| PUT | `/users/{userId}/profile` | yes | Update own profile |
| GET | `/users/{userId}/ratings` | yes | Rating history |
| GET | `/users/{userId}/favorites` | yes | Favorites list |
| GET | `/users/{userId}/recommendations?type=genre\|content` | yes | Recommendations |
| GET | `/media` | public (optional token) | Search, filter and sort media |
| POST | `/media` | yes | Create media |
| GET | `/media/{mediaId}` | public (optional token) | Media details |
| PUT | `/media/{mediaId}` | yes | Update own media |
| DELETE | `/media/{mediaId}` | yes | Delete own media |
| POST | `/media/{mediaId}/rate` | yes | Rate media 1–5 stars |
| POST | `/media/{mediaId}/favorite` | yes | Mark as favorite |
| DELETE | `/media/{mediaId}/favorite` | yes | Remove favorite |
| PUT | `/ratings/{ratingId}` | yes | Update own rating |
| DELETE | `/ratings/{ratingId}` | yes | Delete own rating |
| POST | `/ratings/{ratingId}/like` | yes | Like another user's rating (once) |
| POST | `/ratings/{ratingId}/confirm` | yes | Publish own rating comment |
| GET | `/leaderboard` | public | Users ordered by rating activity |

Search/filter parameters for `GET /media`:

| Parameter | Meaning |
|---|---|
| `title` | Partial title match, case-insensitive |
| `genre` | Case-insensitive exact genre match |
| `mediaType` (alias `type`) | `movie`, `series` or `game` |
| `releaseYear` | Exact release year (1888–2200) |
| `ageRestriction` | Exact age restriction (0–21) |
| `rating` (aliases `minRating`, `minAverageRating`) | Minimum average score (0–5) |
| `sortBy` | `title` (ascending), `year` (newest first), `score`/`average` (best first) |

### Business rules

- One rating per user and media entry; it can be updated or deleted only by its author.
- A rating comment is created unconfirmed and is hidden from other users until its author
  calls `/confirm`. Stars and the average score are always visible.
- Editing the comment resets confirmation. Removing the comment makes confirmation irrelevant.
- A user may like another user's rating at most once; liking one's own rating is forbidden.
- Media entries may only be edited or deleted by their creator.
- Favorites are idempotent: adding twice is harmless, removing twice is harmless.
- The leaderboard contains users with at least one rating, ordered by rating count, then average
  stars, then username.
- Recommendations use the user's ratings of 4 or 5 stars as seeds and can only be requested by
  that user. See [PROTOCOL.md](PROTOCOL.md) for the exact scoring formula.

### HTTP status codes

`200` successful read/update, `201` created, `204` deleted, `400` validation error,
`401` missing/invalid token, `403` ownership violation, `404` not found, `405` wrong method,
`409` conflict (duplicate rating, duplicate like, duplicate username), `413` body too large,
`415` wrong content type, `500` unexpected server error.

## Tests

```bash
mvn test
```

The suite currently contains **177 tests** and needs no database. Repository interfaces are
replaced by in-memory fakes, and a fixed clock is used for token expiry. The suite covers
registration/login, token issue/expiry, ownership, one-rating-per-media, comment confirmation and
visibility, likes (including the one-like rule), favorites, search/filter/sort, average scores,
recommendations (genre and content modes, exclusions, fallback), statistics, leaderboard ordering
and the HTTP layer (routing, auth filter, selected controllers). Regression tests cover the bugs
that were fixed during development (`createStoresTheInputReleaseYear`,
`nonOwnerCannotDeleteAnotherUsersRating`, and the genre-filter tests).

`mvn clean package` runs the tests and produces `target/mrp-server.jar`.

## Demo

Two equivalent demonstrations are included:

```bash
# Run against a running server; uses fresh users on every run.
BASE_URL=http://localhost:8080/api ./demo/curl-demo.sh
```

Import `demo/MRP.postman_collection.json` into Postman. Run the folders in order; the login
requests store the Alice/Bob tokens and user ids in collection variables. The collection covers
auth, media CRUD, filtering, ratings, comments, likes, favorites, recommendations, statistics,
leaderboard and deletion.

## Project layout

```
mrp/
├── pom.xml
├── docker-compose.yml
├── README.md
├── PROTOCOL.md          design, test strategy, SOLID, time tracking
├── src/main/java/at/technikum/mrp/
│   ├── Main.java
│   ├── config/          AppConfig
│   ├── domain/          entities and enums
│   ├── dto/             request/response records
│   ├── http/            server, router, auth filter, request context
│   │   └── controller/  REST controllers
│   ├── persistence/     repository interfaces, Database, schema init
│   │   └── jdbc/        JDBC implementations
│   ├── service/         business logic and exceptions
│   └── util/
├── src/main/resources/schema.sql
├── src/test/java/       unit tests and in-memory fakes
└── demo/                curl script and Postman collection
```
