package at.technikum.mrp.http;

import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.http.controller.UserController;
import at.technikum.mrp.service.AuthService;
import at.technikum.mrp.service.FavoriteService;
import at.technikum.mrp.service.MediaAssembler;
import at.technikum.mrp.service.Pbkdf2PasswordHasher;
import at.technikum.mrp.service.RatingService;
import at.technikum.mrp.service.RecommendationService;
import at.technikum.mrp.service.TokenService;
import at.technikum.mrp.service.UserService;
import at.technikum.mrp.testutil.InMemoryFavoriteRepository;
import at.technikum.mrp.testutil.InMemoryMediaRepository;
import at.technikum.mrp.testutil.InMemoryRatingRepository;
import at.technikum.mrp.testutil.InMemoryTokenRepository;
import at.technikum.mrp.testutil.InMemoryUserRepository;
import at.technikum.mrp.testutil.TestClock;
import at.technikum.mrp.testutil.TestFixtures;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserControllerRatingsTest {
    private ApiServer server;
    private HttpClient client;
    private String baseUrl;
    private User alice;
    private User bob;
    private String aliceToken;
    private long arrivalId;

    @BeforeEach
    void setUp() throws Exception {
        InMemoryUserRepository users = new InMemoryUserRepository();
        InMemoryMediaRepository media = new InMemoryMediaRepository();
        InMemoryRatingRepository ratings = new InMemoryRatingRepository();
        InMemoryFavoriteRepository favorites = new InMemoryFavoriteRepository();
        MediaAssembler assembler = new MediaAssembler();

        alice = users.seed("alice");
        bob = users.seed("bob");
        arrivalId = media.create(TestFixtures.media(0, "Arrival", MediaType.MOVIE, 2016, 12,
                alice.id(), "sci-fi")).id();
        ratings.create(new Rating(0, alice.id(), arrivalId, 5, "Great", false,
                TestFixtures.NOW, TestFixtures.NOW, 0));
        long duneId = media.create(TestFixtures.media(0, "Dune", MediaType.MOVIE, 2021, 12,
                alice.id(), "sci-fi")).id();
        ratings.create(new Rating(0, bob.id(), duneId, 3, null, true,
                TestFixtures.NOW, TestFixtures.NOW, 0));

        UserService userService = new UserService(users, ratings, favorites, media);
        RatingService ratingService = new RatingService(media, ratings, assembler);
        FavoriteService favoriteService = new FavoriteService(media, favorites, ratings, assembler);
        UserController userController = new UserController(userService, ratingService, favoriteService,
                new RecommendationService(media, ratings, favorites, users, assembler));

        TestClock clock = new TestClock(Instant.parse("2026-01-15T10:00:00Z"));
        TokenService tokenService = new TokenService(new InMemoryTokenRepository(), Duration.ofHours(1), clock);
        AuthService authService = new AuthService(users, new Pbkdf2PasswordHasher(1_000), tokenService, clock);
        aliceToken = tokenService.issue(alice.id()).token();

        Router router = new Router();
        router.add("GET", "/api/users/{userId}/ratings", Router.Access.PROTECTED, userController::ratings);

        server = new ApiServer(0, router, authService);
        server.start();
        baseUrl = "http://localhost:" + server.port();
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void ratingHistoryRequiresAuthentication() throws Exception {
        assertEquals(401, get("/api/users/" + alice.id() + "/ratings", null).statusCode());
    }

    @Test
    void unknownUserIsNotFound() throws Exception {
        assertEquals(404, get("/api/users/999/ratings", "Bearer " + aliceToken).statusCode());
    }

    @Test
    void returnsOnlyOwnRatingHistoryWithMediaInfo() throws Exception {
        java.net.http.HttpResponse<String> response =
                get("/api/users/" + alice.id() + "/ratings", "Bearer " + aliceToken);

        assertEquals(200, response.statusCode());
        String body = response.body();
        assertTrue(body.startsWith("[") && body.endsWith("]"));
        assertTrue(body.contains("\"mediaId\":" + arrivalId));
        assertTrue(body.contains("\"mediaTitle\":\"Arrival\""));
        assertTrue(body.contains("\"mediaType\":\"movie\""));
        assertTrue(body.contains("\"stars\":5"));
        assertTrue(body.contains("\"comment\":\"Great\""));
        assertTrue(body.contains("\"commentConfirmed\":false"));
        assertTrue(body.contains("\"createdAt\":\"2025-01-01T12:00:00Z\""));
        assertTrue(body.contains("\"updatedAt\":\"2025-01-01T12:00:00Z\""));
        assertTrue(body.contains("\"likeCount\":0"));
        assertFalse(body.contains("Dune"), "must not contain other users' ratings");
    }

    private java.net.http.HttpResponse<String> get(String path, String authorization) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path)).GET();
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return client.send(request.build(), java.net.http.HttpResponse.BodyHandlers.ofString());
    }
}
