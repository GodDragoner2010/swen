# Media Ratings Platform — Development Protocol

## 1. Goal and scope

The task was to implement a standalone REST backend for a media ratings platform in Java or
C#. The backend had to support users, media entries (movies, series, games), ratings with
comments and likes, favorites, search/filtering, recommendations, statistics and a leaderboard.
The frontend is explicitly out of scope.

The implementation is written in **Java 21**. It uses:

- the JDK HTTP server (`com.sun.net.httpserver.HttpServer`) — no Spring, ASP.NET, JSP or JSF,
- **plain JDBC** with `PreparedStatement` — no ORM,
- **PostgreSQL 16 in Docker** for all persistent data, including login tokens,
- **Gson** only for JSON serialization/deserialization.

The hand-in contains the source code, this protocol, a README, a curl demonstration and a
Postman collection.

**Git link:** <https://github.com/GodDragoner2010/swen>

## 2. Architecture

### 2.1 Layers

```
Client
  │  HTTP/JSON
  ▼
Presentation   http.ApiServer, http.Router, http.AuthFilter, http.controller.*
  │  DTOs / service calls
  ▼
Business logic service.AuthService, MediaService, RatingService, FavoriteService,
               RecommendationService, LeaderboardService, UserService, MediaAssembler
  │  domain objects
  ▼
Domain         domain.User, MediaEntry, Rating, Favorite, AuthToken, MediaType, ...
  │  repository interfaces
  ▼
Persistence    persistence.*Repository, persistence.jdbc.Jdbc*Repository, Database
  │  SQL / PreparedStatement
  ▼
PostgreSQL (Docker)
```

The dependency direction is strictly downward. Controllers do not contain SQL; repositories do
not contain HTTP or business decisions. `Main` is the composition root: it creates the concrete
JDBC repositories and injects them into services and controllers.

### 2.2 Important classes

| Class | Responsibility |
|---|---|
| `http.ApiServer` | Starts `HttpServer`, dispatches requests, maps exceptions to status codes, writes JSON |
| `http.Router` | Matches method + path patterns such as `/api/users/{userId}/profile` and distinguishes 404 from 405 |
| `http.AuthFilter` | Resolves the Bearer token according to the route access level (`PUBLIC`, `OPTIONAL_AUTH`, `PROTECTED`) |
| `http.RequestContext` | Typed access to path/query parameters, the authenticated user and JSON bodies |
| `service.AuthService` | Registration validation, password hashing, login |
| `service.TokenService` | Issues random tokens, validates existence and expiry |
| `service.MediaService` | Media CRUD, ownership, filtering/sorting |
| `service.RatingService` | Rating CRUD, stars validation, comment confirmation, likes, history |
| `service.FavoriteService` | Favorite add/remove/list |
| `service.RecommendationService` | Genre/content recommendations |
| `service.UserService` | Profile update and statistics |
| `service.LeaderboardService` | Active-user ranking |
| `service.MediaAssembler` | Builds response DTOs, computes average score/rating count/favorite count, hides unconfirmed comments |
| `persistence.Database` | Connection handling and transaction scope |
| `persistence.jdbc.*` | SQL mapping for each aggregate |
| `Main` | Wires configuration, repositories, services, controllers and routes |

### 2.3 Class diagram

```mermaid
classDiagram
    direction LR
    ApiServer --> Router
    ApiServer --> AuthFilter : resolves token per route
    AuthFilter --> AuthService : authenticate
    Router --> AuthController
    Router --> UserController
    Router --> MediaController
    Router --> RatingController
    Router --> LeaderboardController

    AuthController --> AuthService
    UserController --> UserService
    UserController --> RatingService
    UserController --> FavoriteService
    UserController --> RecommendationService
    MediaController --> MediaService
    MediaController --> RatingService
    MediaController --> FavoriteService
    RatingController --> RatingService
    LeaderboardController --> LeaderboardService

    AuthService --> UserRepository
    AuthService --> PasswordHasher
    AuthService --> TokenService
    TokenService --> TokenRepository
    MediaService --> MediaRepository
    MediaService --> RatingRepository
    MediaService --> FavoriteRepository
    MediaService --> UserRepository
    MediaService --> MediaAssembler
    RatingService --> RatingRepository
    RatingService --> MediaRepository
    RatingService --> MediaAssembler
    FavoriteService --> FavoriteRepository
    FavoriteService --> MediaRepository
    FavoriteService --> RatingRepository
    FavoriteService --> MediaAssembler
    RecommendationService --> MediaRepository
    RecommendationService --> RatingRepository
    RecommendationService --> FavoriteRepository
    RecommendationService --> UserRepository
    RecommendationService --> MediaAssembler
    UserService --> UserRepository
    UserService --> RatingRepository
    UserService --> FavoriteRepository
    UserService --> MediaRepository
    LeaderboardService --> UserRepository
    LeaderboardService --> RatingRepository

    JdbcUserRepository ..|> UserRepository
    JdbcMediaRepository ..|> MediaRepository
    JdbcRatingRepository ..|> RatingRepository
    JdbcFavoriteRepository ..|> FavoriteRepository
    JdbcTokenRepository ..|> TokenRepository

    class UserRepository { <<interface>> }
    class MediaRepository { <<interface>> }
    class RatingRepository { <<interface>> }
    class FavoriteRepository { <<interface>> }
    class TokenRepository { <<interface>> }
```

### 2.4 Request flow

1. `ApiServer` receives the request and asks the `Router` for a route.
2. `AuthFilter` interprets the `Authorization: Bearer <token>` header according to the route's
   access level. Protected routes reject missing or invalid tokens with `401`.
3. The controller reads the DTO (`RequestContext.body`) and calls a service.
4. The service validates input, checks ownership/business rules and calls repository interfaces.
5. Repositories execute prepared SQL. Multi-statement operations (for example creating media and
   its genres) run in one transaction.
6. `MediaAssembler` converts domain objects to response records.
7. `ApiServer` serializes the response and maps service exceptions to HTTP status codes.

## 3. Data model

```
users(id, username UNIQUE, password_hash, password_salt, email, favorite_genre, created_at)
media(id, title, description, media_type, release_year, age_restriction, creator_id → users,
      created_at)
media_genres(media_id → media, genre, PK(media_id, genre))
ratings(id, user_id → users, media_id → media, stars, comment, comment_confirmed,
        created_at, updated_at, UNIQUE(user_id, media_id))
rating_likes(rating_id → ratings, user_id → users, PK(rating_id, user_id))
favorites(user_id → users, media_id → media, PK(user_id, media_id), created_at)
auth_tokens(token PK, user_id → users, created_at, expires_at)
```

Foreign keys use `ON DELETE CASCADE`, so deleting a media entry removes its genres, ratings,
likes and favorites. The unique constraints `(user_id, media_id)` on ratings and
`(rating_id, user_id)` on rating_likes enforce two key rules at database level as well as in the
service layer.

## 4. Technical decisions

### 4.1 HTTP server

`com.sun.net.httpserver.HttpServer` is part of the JDK, satisfies the "pure HTTP library"
requirement and avoids a full-stack framework. A custom `Router` supports path variables,
public, optional-token and protected routes, 404/405 distinction and JSON error responses. A
single `/api` context delegates every request to `ApiServer.handle`, which keeps request
parsing, status mapping and response writing in one place.

### 4.2 JSON

Gson with records keeps DTOs small. Request and response DTOs are separate from domain records,
so the API shape can differ from the internal model (for example, average score and favorite
flags are computed for responses and never stored in `media`).

### 4.3 Authentication and passwords

- Passwords are hashed with **PBKDF2-HMAC-SHA256**, 120,000 iterations, a random 16-byte salt
  and constant-time comparison (`MessageDigest.isEqual`). Plaintext passwords are never stored
  or logged.
- Tokens are 32 random bytes (Base64 URL, no padding), stored in `auth_tokens` with `expires_at`.
  The default lifetime is 24 hours. Expired tokens are rejected and deleted.
- All mutations and all personal read endpoints require a Bearer token. Public endpoints are
  registration, login, health, media browsing and the leaderboard.
- `AuthFilter` is the single place that resolves the caller; controllers use
  `RequestContext.requireUserId()`/`userId()` and never parse the header themselves.
- Ownership checks are performed in services, not only in controllers:
  - media edit/delete: `creator_id == authenticated user`,
  - rating edit/delete/confirm: `rating.user_id == authenticated user`,
  - liking one's own rating is forbidden,
  - recommendations and profile updates are personal.

### 4.4 Transactions and SQL safety

`Database` stores the active transaction connection in a `ThreadLocal`. `inTransaction(...)`
opens a connection, disables auto-commit, commits on success and rolls back on any exception.
Repositories reuse the thread-local connection, so a service can combine several repository
operations atomically. Nested calls join the existing transaction.

Every value is passed through `PreparedStatement`; no SQL is built by concatenating user input.
Sorting and filtering are done in the application layer, which also avoids dynamic SQL.

### 4.5 Filtering, sorting and statistics

- Title filter: case-insensitive substring match.
- Genre filter: case-insensitive exact match against any genre.
- `mediaType`, `releaseYear` and `ageRestriction`: exact match.
- `rating`: minimum **average** score; media without ratings are excluded when this value is > 0.
- Sorting: title ascending (case-insensitive), year **descending** (newest first), score
  **descending** (best first).
- Average score: arithmetic mean of all stars, rounded to two decimals; it is computed by
  `MediaAssembler` for media summaries and rating responses.
- User statistics: number of ratings, average stars given, favorite genre, number of favorites,
  number of created media entries and likes received on the user's ratings.
- Favorite genre: most frequent genre among the media the user rated; ties are broken
  alphabetically; if the user has no ratings, the profile field is used.
- Leaderboard: only users with at least one rating, ordered by rating count descending, then
  average stars descending, then username.

### 4.6 Comment confirmation

A rating with a comment is created with `comment_confirmed = false`. The stars and the average
score are public immediately, but the comment text is only included in rating and history
responses when

- the comment is confirmed, or
- the requester is the author of the rating.

Changing the comment resets confirmation; removing the comment marks the rating as confirmed
(there is nothing to hide). Confirmation is done by the rating's author via
`POST /api/ratings/{ratingId}/confirm`.

### 4.7 Recommendation algorithm

**Seeds** are the user's ratings with 4 or 5 stars. **Candidates** are media that the user has
not rated and did not create. For each candidate the following features are calculated:

- `g` = number of candidate genres that also appear in at least one seed (case-insensitive),
- `t` = 1 if the candidate's media type matches any seed type, otherwise 0,
- `a` = maximum age-restriction similarity to a seed:
  `1 − min(21, |candidateAge − seedAge|) / 21`,
- `q` = candidate average score / 5,
- `p` = min(candidate favorite count, 10) / 10.

The request parameter `type` selects the weighting:

```
type=genre   score = 3.0*g + 0.5*t + 0.5*a + 0.5*q + 0.2*p
             candidates with g = 0 are removed
type=content score = 1.0*g + 2.0*t + 1.5*a + 0.5*q + 0.2*p
```

Results are sorted by score descending, then average score, then title, and limited to 10.
If the user has no 4/5-star ratings (cold start), the service falls back to the top-rated
unrated, non-own media sorted by average score, favorite count and title. The API returns the
score, shared genres and a human-readable reason for each recommendation.

## 5. API

The full API contract follows the assignment's `openapi-mrp.yaml`:

- `POST /users/register`, `POST /users/login`
- `GET/PUT /users/{userId}/profile`
- `GET /users/{userId}/ratings`, `GET /users/{userId}/favorites`
- `GET /users/{userId}/recommendations?type=genre|content`
- `GET/POST /media`, `GET/PUT/DELETE /media/{mediaId}`
- `POST /media/{mediaId}/rate`, `POST/DELETE /media/{mediaId}/favorite`
- `PUT/DELETE /ratings/{ratingId}`, `POST /ratings/{ratingId}/like`,
  `POST /ratings/{ratingId}/confirm`
- `GET /leaderboard`

One additional diagnostic endpoint, `GET /health`, is public and is used by the demo script.

Status code mapping: `400` validation, `401` missing/invalid token, `403` ownership violation,
`404` unknown resource/route, `405` wrong method, `409` duplicate username/rating/like,
`413` body too large, `415` wrong content type, `500` unexpected error.

## 6. Unit tests

Run with `mvn test`. The suite contains **177 tests**. They are isolated tests: repository
interfaces are replaced by in-memory fakes, so no Docker or PostgreSQL is needed. Token tests use
a controllable `TestClock`, and password tests use a lower PBKDF2 iteration count only for speed.
Selected HTTP tests start the real `ApiServer` on an ephemeral port and exercise routing, the
auth filter and representative controllers end-to-end over HTTP.

| Test class | Tests | Focus / why it is tested |
|---|---:|---|
| `AuthServiceTest` | 17 | Trimming, hashing (hash ≠ plaintext), unique salts, duplicate usernames, invalid username/password, valid/invalid login, token creation, unknown tokens |
| `AuthFilterTest` | 7 | Bearer parsing, case-insensitive scheme, missing/invalid/expired tokens, public and optional-auth routes |
| `ApiServerAuthTest` | 4 | Real HTTP server: public route without token, 401 + `WWW-Authenticate` on protected routes, invalid token, valid token exposing the user id |
| `TokenServiceTest` | 5 | Distinct token issue, validation, expiry and deletion, unknown/blank tokens |
| `PasswordHasherTest` | 3 | Salt uniqueness, deterministic verification, wrong password, missing input |
| `MediaServiceTest` | 21 | Normalization, validation, creator ownership, update/delete, `get`, release-year regression |
| `MediaSearchTest` | 16 | All filters, combined filters, all sort orders, unrated media last, invalid filter values, sort parsing |
| `MediaSearchControllerTest` | 4 | Real HTTP layer for list/search/sort plus query-parameter validation |
| `MediaAssemblerTest` | 6 | Average/count aggregation, anonymous favorite handling, comment visibility, missing media tolerance |
| `RatingServiceTest` | 34 | Star range, one rating per user/media, ownership, comment confirmation/reset, removing comments, confirmation authorization, one-like rule, self-like ban, deletion, history visibility, delete-ownership regression |
| `FavoriteServiceTest` | 11 | Add, idempotent add, remove, list isolation, unknown media, deleted media, aggregates |
| `RecommendationServiceTest` | 15 | Genre/content ranking, exclusions of rated/own media, fallback, invalid type, unknown user, limits, tie-breaking |
| `LeaderboardServiceTest` | 7 | Count/average ordering, exclusion of users without ratings, tie-breaking, rounding |
| `UserServiceTest` | 16 | Rating/favorite/media/like statistics, favorite genre, ownership, profile update, invalid email, unknown user |
| `UserControllerRatingsTest` | 3 | Rating history over HTTP: authentication, unknown user, own history with media info |
| `UserControllerRecommendationsTest` | 4 | Recommendations over HTTP: authentication, self-only rule, results, invalid type |
| `RouterTest` | 4 | Path variables, method mismatch, unknown path, trailing slash |

The tests assert behavior rather than getters/setters. They cover the rules that are easiest to
break and hardest to see manually: ownership, uniqueness, confirmation visibility, like
uniqueness, score aggregation and recommendation ordering. Regression tests were added for every
deliberately introduced bug: release-year off-by-one (`createStoresTheInputReleaseYear`), rating
delete ownership (`nonOwnerCannotDeleteAnotherUsersRating`) and the ignored genre filter
(`genreFilterExcludesMediaWithoutThatGenre`, `filtersByGenreCaseInsensitiveExactMatch`).

In addition to the unit tests, the implementation can be exercised end-to-end against the Docker
PostgreSQL instance with `demo/curl-demo.sh` (registration, login, CRUD, filtering, ratings,
comments, likes, favorites, recommendations, profile, leaderboard, deletion, 401/403/409/404
cases).

## 7. SOLID principles in this code base

**Single Responsibility Principle.** `MediaService` decides business rules for media entries,
`JdbcMediaRepository` only maps rows to objects and executes SQL, `MediaController` only handles
HTTP input/output, and `MediaAssembler` only builds response representations. A change to SQL
does not touch business rules, and a change to an endpoint does not touch SQL. `AuthFilter` has
exactly one job: turn the `Authorization` header into an authenticated user id.

**Open/Closed Principle.** `ApiServer` is closed for modification but open for extension through
`Router.add(...)`: new endpoints are added in `Main` without changing the server, request parsing
or error handling. New repository implementations can be added behind the existing interfaces.
The recommendation weighting is selected by a parameter and computed in one place, so another
strategy can be added without touching controllers.

**Liskov Substitution / testability.** Services depend on `UserRepository`, `MediaRepository`,
etc. The in-memory fakes used by the tests are substitutable implementations of those interfaces;
the service tests run against them without knowing about JDBC. `InMemoryUserRepository`,
`InMemoryMediaRepository`, `InMemoryRatingRepository`, `InMemoryFavoriteRepository` and
`InMemoryTokenRepository` therefore have to honour the same contracts (for example returning a
generated id from `create`), and any violation would surface in the service tests.

**Interface Segregation Principle.** Repositories are split by aggregate (`UserRepository`,
`MediaRepository`, `RatingRepository`, `FavoriteRepository`, `TokenRepository`) instead of one
large data-access interface. A service only depends on the operations it actually uses; for
example `TokenService` sees only `TokenRepository` and knows nothing about media or users.

**Dependency Inversion Principle.** High-level services do not instantiate JDBC classes. They
receive interfaces through constructors; `Main` (composition root) chooses the JDBC
implementations. This is what makes the 177 unit tests possible without a database. The same
principle is visible in `Pbkdf2PasswordHasher` behind the `PasswordHasher` interface, which lets
tests use a cheaper iteration count.

## 8. Problems encountered and solutions

1. **No web framework allowed.** Spring would have provided routing, JSON and validation out of
   the box. Solution: a small `Router` with path variables, a single `ApiServer` context,
   centralized exception-to-status mapping and a `RequestContext` helper for JSON/query/path
   access. This kept the HTTP layer explicit and dependency-free.

2. **No ORM allowed.** All mapping is manual JDBC. The risk is scattered SQL and connection
   handling. Solution: one repository implementation per aggregate, a shared `Database` helper,
   `PreparedStatement` everywhere, and transaction scoping in one place. Media genres are loaded
   in a separate query and joined in memory to avoid duplicated media rows.

3. **Transactions across several repositories.** Creating a media entry writes `media` and
   `media_genres`; deleting relies on cascades. A service may also combine ratings, likes and
   favorites. Solution: `Database` keeps the active connection in a `ThreadLocal`;
   `inTransaction` commits or rolls back once. Nested calls join the existing transaction.

4. **Comment visibility.** "Comments require confirmation before public visibility" must not
   leak the comment through any response. Solution: visibility is decided in
   `Rating.commentVisibleTo` and applied centrally in `MediaAssembler` for rating responses and
   rating history. Updating a comment resets confirmation; removing it makes confirmation
   irrelevant.

5. **Token expiry and deterministic tests.** Token validation must reject expired tokens and
   tests must not sleep. Solution: `TokenService` takes a `Clock`; production uses the system
   clock, tests use `TestClock` and advance time explicitly. Expired tokens are deleted when
   they are encountered.

6. **Race conditions on uniqueness.** Two simultaneous requests could both try to create the
   first rating or like. Solution: service checks for friendly `409` messages, and database
   unique constraints (`uq_rating_user_media`, `rating_likes` primary key) act as a second line
   of defence. Favorite inserts and likes use `ON CONFLICT DO NOTHING`.

7. **Local port conflicts during verification.** Host port 5432 and HTTP port 8080 were already
   occupied on the development machine. Solution: `docker-compose.yml` uses
   `${MRP_DB_PORT:-5432}`, and the application reads `MRP_PORT` / `MRP_DB_URL` from the
   environment. The defaults remain the values required by the specification.

8. **Search/filter without dynamic SQL.** Dynamic SQL is a common source of injection bugs.
   Solution: the repository loads media with a fixed query; `MediaService` performs
   title/genre/type/year/age/min-rating filtering and sorting in Java. This is easy to unit test
   and avoids concatenating SQL. The data volume of this coursework makes this trade-off
   acceptable.

9. **One rating per user and media.** The rule appears in three places for good reason: the
   service produces a readable `409`, the unique constraint protects against races, and the
   tests document the behaviour. The same pattern is used for rating likes and favorites.

## 9. Time tracking

| Task | Hours |
|---|---:|
| Reading specification, OpenAPI contract and checklists | 2.0 |
| Architecture and package/class design | 2.0 |
| Database schema, Docker setup, schema initialization | 1.5 |
| Domain model, DTOs, repository interfaces | 2.0 |
| JDBC repositories and transaction handling | 4.0 |
| Authentication, PBKDF2, token service, auth filter | 3.0 |
| Media CRUD, search, filtering, sorting | 3.5 |
| Ratings, comments, confirmation, likes | 3.0 |
| Favorites | 1.0 |
| Recommendations and statistics | 3.0 |
| Leaderboard | 1.0 |
| HTTP server, router, controllers, error mapping | 3.5 |
| Unit tests and in-memory fakes | 5.0 |
| End-to-end verification, curl demo, Postman collection | 2.5 |
| README and protocol | 2.5 |
| **Total** | **39.5** |

## 10. Lessons learned

- A layered design pays off most when the layers are enforced by dependencies: services only see
  repository interfaces, which made the unit tests fast and independent of PostgreSQL.
- Authorization must be enforced in the business layer, not only by hiding endpoints in the
  router. Ownership checks for media, ratings, confirmations, profile updates and recommendations
  are explicit service rules.
- Database constraints are a useful safety net for business rules that can race (one rating per
  user/media, one like per user/rating).
- Writing the HTTP layer by hand makes status codes, headers and error bodies visible; it also
  makes it obvious how much a framework normally does.
- The exact wording of requirements matters: "comments require confirmation" was implemented as
  comment visibility, while stars and average scores remain public.
- Deterministic clocks and in-memory repositories make edge-case tests (expiry, ordering,
  visibility) simple and repeatable.
- Keeping the README, protocol, curl script and Postman collection in the repository forces the
  documented request/response shapes to be checked against the running server, which caught
  several mismatches early.

## 11. Git

**Git link:** <https://github.com/GodDragoner2010/swen>
