package at.technikum.mrp.http;

import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.http.controller.MediaController;
import at.technikum.mrp.service.AuthService;
import at.technikum.mrp.service.FavoriteService;
import at.technikum.mrp.service.MediaAssembler;
import at.technikum.mrp.service.MediaService;
import at.technikum.mrp.service.Pbkdf2PasswordHasher;
import at.technikum.mrp.service.RatingService;
import at.technikum.mrp.service.TokenService;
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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaSearchControllerTest {
    private ApiServer server;
    private HttpClient client;
    private String baseUrl;

    @BeforeEach
    void setUp() throws Exception {
        InMemoryUserRepository users = new InMemoryUserRepository();
        InMemoryMediaRepository media = new InMemoryMediaRepository();
        InMemoryRatingRepository ratings = new InMemoryRatingRepository();
        InMemoryFavoriteRepository favorites = new InMemoryFavoriteRepository();
        MediaAssembler assembler = new MediaAssembler();

        User alice = users.seed("alice");
        long inceptionId = media.create(TestFixtures.media(0, "Inception", MediaType.MOVIE, 2010, 12,
                alice.id(), "sci-fi", "thriller")).id();
        media.create(TestFixtures.media(0, "The Office", MediaType.SERIES, 2005, 12,
                alice.id(), "comedy")).id();
        long duneId = media.create(TestFixtures.media(0, "Dune", MediaType.MOVIE, 2021, 12,
                alice.id(), "sci-fi")).id();
        ratings.create(new Rating(0, alice.id(), inceptionId, 5, null, true,
                TestFixtures.NOW, TestFixtures.NOW, 0));
        ratings.create(new Rating(0, alice.id(), duneId, 3, null, true,
                TestFixtures.NOW, TestFixtures.NOW, 0));

        MediaService mediaService = new MediaService(media, ratings, favorites, users, assembler);
        RatingService ratingService = new RatingService(media, ratings, assembler);
        FavoriteService favoriteService = new FavoriteService(media, favorites, ratings, assembler);
        MediaController mediaController = new MediaController(mediaService, ratingService, favoriteService);

        TestClock clock = new TestClock(Instant.parse("2026-01-15T10:00:00Z"));
        TokenService tokenService = new TokenService(new InMemoryTokenRepository(), Duration.ofHours(1), clock);
        AuthService authService = new AuthService(users, new Pbkdf2PasswordHasher(1_000), tokenService, clock);

        Router router = new Router();
        router.add("GET", "/api/media", Router.Access.OPTIONAL_AUTH, mediaController::list);

        server = new ApiServer(0, router, authService);
        server.start();
        baseUrl = "http://localhost:" + server.port() + "/api";
        client = HttpClient.newHttpClient();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @Test
    void listsAllMediaSortedByTitleByDefault() throws Exception {
        HttpResponse<String> response = get("/media");
        assertEquals(200, response.statusCode());
        assertTrue(ordered(response.body(), "Dune", "Inception", "The Office"));
    }

    @Test
    void filtersByTitleGenreTypeYearAgeAndRating() throws Exception {
        assertTrue(get("/media?title=incep").body().contains("Inception"));
        assertFalse(get("/media?title=incep").body().contains("Dune"));
        assertTrue(ordered2(get("/media?genre=sci-fi").body(), "Dune", "Inception"));
        assertFalse(get("/media?genre=sci-fi").body().contains("The Office"));
        assertTrue(get("/media?mediaType=series").body().contains("The Office"));
        assertFalse(get("/media?mediaType=series").body().contains("Inception"));
        assertTrue(get("/media?type=movie").body().contains("Inception"));
        assertTrue(get("/media?releaseYear=2010").body().contains("Inception"));
        assertFalse(get("/media?releaseYear=2010").body().contains("Dune"));
        assertTrue(get("/media?ageRestriction=12").body().contains("Inception"));
        assertTrue(get("/media?rating=4").body().contains("Inception"));
        assertFalse(get("/media?rating=4").body().contains("Dune"));
        assertTrue(get("/media?minRating=4").body().contains("Inception"));
    }

    @Test
    void sortsByTitleYearAndAverage() throws Exception {
        assertTrue(ordered(get("/media?sortBy=title").body(), "Dune", "Inception", "The Office"));
        assertTrue(ordered(get("/media?sortBy=year").body(), "Dune", "Inception", "The Office"));
        assertTrue(ordered(get("/media?sortBy=score").body(), "Inception", "Dune", "The Office"));
        assertTrue(ordered(get("/media?sortBy=average").body(), "Inception", "Dune", "The Office"));
    }

    @Test
    void rejectsInvalidQueryParameters() throws Exception {
        assertEquals(400, get("/media?sortBy=bogus").statusCode());
        assertEquals(400, get("/media?mediaType=book").statusCode());
        assertEquals(400, get("/media?releaseYear=abc").statusCode());
        assertEquals(400, get("/media?ageRestriction=99").statusCode());
        assertEquals(400, get("/media?rating=6").statusCode());
        assertEquals(400, get("/media?rating=abc").statusCode());
    }

    private HttpResponse<String> get(String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + path)).GET().build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static boolean ordered2(String body, String first, String second) {
        int firstIndex = body.indexOf("\"title\":\"" + first + "\"");
        int secondIndex = body.indexOf("\"title\":\"" + second + "\"");
        return firstIndex >= 0 && secondIndex > firstIndex;
    }

    private static boolean ordered(String body, String first, String second, String third) {
        int firstIndex = body.indexOf("\"title\":\"" + first + "\"");
        int secondIndex = body.indexOf("\"title\":\"" + second + "\"");
        int thirdIndex = body.indexOf("\"title\":\"" + third + "\"");
        return firstIndex >= 0 && secondIndex > firstIndex && thirdIndex > secondIndex;
    }
}
