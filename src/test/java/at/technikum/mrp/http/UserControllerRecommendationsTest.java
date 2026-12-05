package at.technikum.mrp.http;

import at.technikum.mrp.domain.MediaType;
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
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserControllerRecommendationsTest {
    private ApiServer server;
    private HttpClient client;
    private String baseUrl;
    private User alice;
    private User bob;
    private String aliceToken;

    @BeforeEach
    void setUp() throws Exception {
        InMemoryUserRepository users = new InMemoryUserRepository();
        InMemoryMediaRepository media = new InMemoryMediaRepository();
        InMemoryRatingRepository ratings = new InMemoryRatingRepository();
        InMemoryFavoriteRepository favorites = new InMemoryFavoriteRepository();
        MediaAssembler assembler = new MediaAssembler();

        alice = users.seed("alice");
        bob = users.seed("bob");
        long seedId = media.create(TestFixtures.media(0, "Interstellar", MediaType.MOVIE, 2014, 12,
                bob.id(), "sci-fi", "drama")).id();
        media.create(TestFixtures.media(0, "Arrival", MediaType.MOVIE, 2016, 12,
                bob.id(), "sci-fi", "drama"));
        ratings.create(TestFixtures.rating(0, alice.id(), seedId, 5, null, true));

        UserService userService = new UserService(users, ratings, favorites, media);
        RatingService ratingService = new RatingService(media, ratings, assembler);
        FavoriteService favoriteService = new FavoriteService(media, favorites, ratings, assembler);
        RecommendationService recommendationService = new RecommendationService(media, ratings, favorites,
                users, assembler);
        UserController userController = new UserController(userService, ratingService, favoriteService,
                recommendationService);

        TestClock clock = new TestClock(Instant.parse("2026-01-15T10:00:00Z"));
        TokenService tokenService = new TokenService(new InMemoryTokenRepository(), Duration.ofHours(1), clock);
        AuthService authService = new AuthService(users, new Pbkdf2PasswordHasher(1_000), tokenService, clock);
        aliceToken = tokenService.issue(alice.id()).token();

        Router router = new Router();
        router.add("GET", "/api/users/{userId}/recommendations", Router.Access.PROTECTED,
                userController::recommendations);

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
    void recommendationsRequireAuthentication() throws Exception {
        assertEquals(401, get("/api/users/" + alice.id() + "/recommendations", null).statusCode());
    }

    @Test
    void cannotRequestAnotherUsersRecommendations() throws Exception {
        assertEquals(403, get("/api/users/" + bob.id() + "/recommendations",
                "Bearer " + aliceToken).statusCode());
    }

    @Test
    void returnsRecommendationsBasedOnHighlyRatedMedia() throws Exception {
        HttpResponse<String> response =
                get("/api/users/" + alice.id() + "/recommendations?type=genre", "Bearer " + aliceToken);

        assertEquals(200, response.statusCode());
        String body = response.body();
        assertTrue(body.startsWith("[") && body.endsWith("]"));
        assertTrue(body.contains("\"title\":\"Arrival\""));
        assertTrue(body.contains("\"sharedGenres\":[\"sci-fi\",\"drama\"]"));
        assertTrue(body.contains("\"score\":"));
        assertTrue(body.contains("\"reason\":\"Shares genres"));
    }

    @Test
    void rejectsUnknownRecommendationType() throws Exception {
        assertEquals(400, get("/api/users/" + alice.id() + "/recommendations?type=random",
                "Bearer " + aliceToken).statusCode());
    }

    private HttpResponse<String> get(String path, String authorization) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path)).GET();
        if (authorization != null) {
            request.header("Authorization", authorization);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
