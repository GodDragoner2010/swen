package at.technikum.mrp;

import at.technikum.mrp.config.AppConfig;
import at.technikum.mrp.http.ApiServer;
import at.technikum.mrp.http.Router;
import at.technikum.mrp.http.controller.AuthController;
import at.technikum.mrp.http.controller.HealthController;
import at.technikum.mrp.http.controller.LeaderboardController;
import at.technikum.mrp.http.controller.MediaController;
import at.technikum.mrp.http.controller.RatingController;
import at.technikum.mrp.http.controller.UserController;
import at.technikum.mrp.persistence.Database;
import at.technikum.mrp.persistence.FavoriteRepository;
import at.technikum.mrp.persistence.MediaRepository;
import at.technikum.mrp.persistence.RatingRepository;
import at.technikum.mrp.persistence.SchemaInitializer;
import at.technikum.mrp.persistence.TokenRepository;
import at.technikum.mrp.persistence.UserRepository;
import at.technikum.mrp.persistence.jdbc.JdbcFavoriteRepository;
import at.technikum.mrp.persistence.jdbc.JdbcMediaRepository;
import at.technikum.mrp.persistence.jdbc.JdbcRatingRepository;
import at.technikum.mrp.persistence.jdbc.JdbcTokenRepository;
import at.technikum.mrp.persistence.jdbc.JdbcUserRepository;
import at.technikum.mrp.service.AuthService;
import at.technikum.mrp.service.FavoriteService;
import at.technikum.mrp.service.LeaderboardService;
import at.technikum.mrp.service.MediaAssembler;
import at.technikum.mrp.service.MediaService;
import at.technikum.mrp.service.PasswordHasher;
import at.technikum.mrp.service.Pbkdf2PasswordHasher;
import at.technikum.mrp.service.RatingService;
import at.technikum.mrp.service.RecommendationService;
import at.technikum.mrp.service.TokenService;
import at.technikum.mrp.service.UserService;

import java.time.Duration;

public final class Main {
    private Main() {
    }

    public static void main(String[] args) throws Exception {
        AppConfig config = AppConfig.fromEnvironment();

        Database database = new Database(config.dbUrl(), config.dbUser(), config.dbPassword());
        database.waitUntilAvailable(30, Duration.ofSeconds(2));
        new SchemaInitializer(database).initialize();

        UserRepository userRepository = new JdbcUserRepository(database);
        MediaRepository mediaRepository = new JdbcMediaRepository(database);
        RatingRepository ratingRepository = new JdbcRatingRepository(database);
        FavoriteRepository favoriteRepository = new JdbcFavoriteRepository(database);
        TokenRepository tokenRepository = new JdbcTokenRepository(database);
        PasswordHasher passwordHasher = new Pbkdf2PasswordHasher();
        TokenService tokenService = new TokenService(tokenRepository, config.tokenTtl());
        AuthService authService = new AuthService(userRepository, passwordHasher, tokenService);
        AuthController authController = new AuthController(authService);
        MediaService mediaService = new MediaService(mediaRepository, ratingRepository, favoriteRepository,
                userRepository, new MediaAssembler());
        RatingService ratingService = new RatingService(mediaRepository, ratingRepository, new MediaAssembler());
        UserService userService = new UserService(userRepository, ratingRepository, favoriteRepository, mediaRepository);
        FavoriteService favoriteService = new FavoriteService(mediaRepository, favoriteRepository,
                ratingRepository, new MediaAssembler());
        RecommendationService recommendationService = new RecommendationService(mediaRepository, ratingRepository,
                favoriteRepository, userRepository, new MediaAssembler());
        LeaderboardService leaderboardService = new LeaderboardService(userRepository, ratingRepository);
        MediaController mediaController = new MediaController(mediaService, ratingService, favoriteService);
        RatingController ratingController = new RatingController(ratingService);
        UserController userController = new UserController(userService, ratingService, favoriteService,
                recommendationService);
        LeaderboardController leaderboardController = new LeaderboardController(leaderboardService);

        Router router = new Router();
        router.add("GET", "/api/health", Router.Access.PUBLIC, new HealthController()::health);
        router.add("POST", "/api/users/register", Router.Access.PUBLIC, authController::register);
        router.add("POST", "/api/users/login", Router.Access.PUBLIC, authController::login);
        router.add("GET", "/api/media", Router.Access.OPTIONAL_AUTH, mediaController::list);
        router.add("POST", "/api/media", Router.Access.PROTECTED, mediaController::create);
        router.add("GET", "/api/media/{mediaId}", Router.Access.OPTIONAL_AUTH, mediaController::get);
        router.add("PUT", "/api/media/{mediaId}", Router.Access.PROTECTED, mediaController::update);
        router.add("DELETE", "/api/media/{mediaId}", Router.Access.PROTECTED, mediaController::delete);
        router.add("POST", "/api/media/{mediaId}/rate", Router.Access.PROTECTED, mediaController::rate);
        router.add("POST", "/api/media/{mediaId}/favorite", Router.Access.PROTECTED, mediaController::favorite);
        router.add("DELETE", "/api/media/{mediaId}/favorite", Router.Access.PROTECTED, mediaController::unfavorite);
        router.add("GET", "/api/users/{userId}/profile", Router.Access.PROTECTED, userController::profile);
        router.add("PUT", "/api/users/{userId}/profile", Router.Access.PROTECTED, userController::updateProfile);
        router.add("GET", "/api/users/{userId}/ratings", Router.Access.PROTECTED, userController::ratings);
        router.add("GET", "/api/users/{userId}/favorites", Router.Access.PROTECTED, userController::favorites);
        router.add("GET", "/api/users/{userId}/recommendations", Router.Access.PROTECTED,
                userController::recommendations);
        router.add("PUT", "/api/ratings/{ratingId}", Router.Access.PROTECTED, ratingController::update);
        router.add("DELETE", "/api/ratings/{ratingId}", Router.Access.PROTECTED, ratingController::delete);
        router.add("POST", "/api/ratings/{ratingId}/confirm", Router.Access.PROTECTED, ratingController::confirm);
        router.add("POST", "/api/ratings/{ratingId}/like", Router.Access.PROTECTED, ratingController::like);
        router.add("GET", "/api/leaderboard", Router.Access.PUBLIC, leaderboardController::leaderboard);

        ApiServer server = new ApiServer(config.port(), router, authService);
        Runtime.getRuntime().addShutdownHook(new Thread(server::stop));
        server.start();

        System.out.printf("MRP listening on http://localhost:%d/api%n", server.port());
        System.out.printf("Database: %s (user %s)%n", config.dbUrl(), config.dbUser());
    }
}
