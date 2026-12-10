package at.technikum.mrp.service;

import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.dto.ProfileUpdateRequest;
import at.technikum.mrp.dto.UserProfileResponse;
import at.technikum.mrp.dto.UserStatsResponse;
import at.technikum.mrp.testutil.InMemoryFavoriteRepository;
import at.technikum.mrp.testutil.InMemoryMediaRepository;
import at.technikum.mrp.testutil.InMemoryRatingRepository;
import at.technikum.mrp.testutil.InMemoryUserRepository;
import at.technikum.mrp.testutil.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class UserServiceTest {
    private InMemoryUserRepository users;
    private InMemoryRatingRepository ratings;
    private InMemoryFavoriteRepository favorites;
    private InMemoryMediaRepository media;
    private UserService service;
    private User alice;
    private User bob;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        ratings = new InMemoryRatingRepository();
        favorites = new InMemoryFavoriteRepository();
        media = new InMemoryMediaRepository();
        service = new UserService(users, ratings, favorites, media);
        alice = users.seed("alice");
        bob = users.seed("bob");
    }

    @Test
    void profileReturnsUserAndZeroedStatsWhenNoActivity() {
        UserProfileResponse profile = service.getProfile(alice.id());

        assertEquals(alice.id(), profile.id());
        assertEquals("alice", profile.username());
        assertNull(profile.email());
        assertNull(profile.favoriteGenre());
        assertEquals(TestFixtures.NOW.toString(), profile.createdAt());

        UserStatsResponse stats = profile.stats();
        assertEquals(0, stats.totalRatings());
        assertEquals(0.0, stats.averageRatingGiven());
        assertNull(stats.favoriteGenre());
        assertEquals(0, stats.totalFavorites());
        assertEquals(0, stats.mediaCreated());
        assertEquals(0, stats.likesReceived());
    }

    @Test
    void profileComputesRatingCountsAverageAndFavoriteGenre() {
        MediaEntry sciFi = media.create(TestFixtures.media(0, "Dune", MediaType.MOVIE, 2021, 12,
                bob.id(), "sci-fi"));
        MediaEntry comedy = media.create(TestFixtures.media(0, "The Office", MediaType.SERIES, 2005, 6,
                bob.id(), "comedy"));
        MediaEntry sciFiSeries = media.create(TestFixtures.media(0, "Foundation", MediaType.SERIES, 2021, 12,
                bob.id(), "sci-fi"));

        ratings.create(rating(alice.id(), sciFi.id(), 5, 0));
        ratings.create(rating(alice.id(), comedy.id(), 4, 0));
        ratings.create(rating(alice.id(), sciFiSeries.id(), 2, 0));

        UserStatsResponse stats = service.getProfile(alice.id()).stats();

        assertEquals(3, stats.totalRatings());
        assertEquals(3.67, stats.averageRatingGiven()); // (5 + 4 + 2) / 3 = 3.666... -> 3.67
        assertEquals("sci-fi", stats.favoriteGenre());
    }

    @Test
    void favoriteGenreBreaksTiesAlphabeticallyAndIgnoresCase() {
        MediaEntry a = media.create(TestFixtures.media(0, "A", MediaType.MOVIE, 2020, 0, bob.id(), "Sci-Fi"));
        MediaEntry b = media.create(TestFixtures.media(0, "B", MediaType.MOVIE, 2020, 0, bob.id(), "comedy"));

        ratings.create(rating(alice.id(), a.id(), 5, 0));
        ratings.create(rating(alice.id(), b.id(), 5, 0));

        assertEquals("comedy", service.getProfile(alice.id()).stats().favoriteGenre());
    }

    @Test
    void favoriteGenreFallsBackToUserPreferenceWhenNothingRated() {
        users.updateProfile(alice.id(), null, "horror");

        assertEquals("horror", service.getProfile(alice.id()).stats().favoriteGenre());
    }

    @Test
    void profileCountsFavoritesMediaCreatedAndLikesReceived() {
        MediaEntry own = media.create(TestFixtures.media(0, "Own", MediaType.MOVIE, 2020, 0, alice.id(), "drama"));
        MediaEntry other = media.create(TestFixtures.media(0, "Other", MediaType.MOVIE, 2020, 0, bob.id(), "drama"));
        ratings.create(rating(alice.id(), other.id(), 5, 3));
        favorites.add(alice.id(), own.id());
        favorites.add(alice.id(), other.id());

        UserStatsResponse stats = service.getProfile(alice.id()).stats();

        assertEquals(1, stats.mediaCreated());
        assertEquals(2, stats.totalFavorites());
        assertEquals(3, stats.likesReceived());
        assertEquals(1, stats.totalRatings());
    }

    @Test
    void unknownUserIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.getProfile(999));
    }

    @Test
    void updateProfileStoresEmailAndFavoriteGenreAndReturnsRefreshedProfile() {
        UserProfileResponse profile = service.updateProfile(
                alice.id(),
                alice.id(),
                new ProfileUpdateRequest("alice@example.com", " sci-fi ")
        );

        assertEquals("alice@example.com", profile.email());
        assertEquals("sci-fi", profile.favoriteGenre());
        assertEquals(alice.id(), profile.id());
        assertEquals("alice@example.com", users.findById(alice.id()).orElseThrow().email());
        assertEquals("sci-fi", users.findById(alice.id()).orElseThrow().favoriteGenre());
    }

    @Test
    void updateProfileClearsOptionalFieldsWhenOmittedOrBlank() {
        service.updateProfile(alice.id(), alice.id(), new ProfileUpdateRequest("alice@example.com", "sci-fi"));

        UserProfileResponse profile = service.updateProfile(
                alice.id(),
                alice.id(),
                new ProfileUpdateRequest(" ", null)
        );

        assertNull(profile.email());
        assertNull(profile.favoriteGenre());
    }

    @Test
    void updateProfileTrimsEmail() {
        UserProfileResponse profile = service.updateProfile(
                alice.id(),
                alice.id(),
                new ProfileUpdateRequest("  alice@example.com  ", null)
        );

        assertEquals("alice@example.com", profile.email());
    }

    @Test
    void updateProfileRejectsInvalidEmail() {
        assertThrows(ValidationException.class, () -> service.updateProfile(
                alice.id(), alice.id(), new ProfileUpdateRequest("not-an-email", null)));
    }

    @Test
    void updateProfileRejectsTooLongFavoriteGenre() {
        assertThrows(ValidationException.class, () -> service.updateProfile(
                alice.id(), alice.id(), new ProfileUpdateRequest(null, "x".repeat(81))));
    }

    @Test
    void updateProfileRejectsNullRequest() {
        assertThrows(ValidationException.class, () -> service.updateProfile(alice.id(), alice.id(), null));
    }

    @Test
    void updateProfileRequiresSelf() {
        assertThrows(ForbiddenException.class, () -> service.updateProfile(
                bob.id(), alice.id(), new ProfileUpdateRequest(null, null)));
    }

    @Test
    void updateProfileUnknownUserIsNotFound() {
        assertThrows(NotFoundException.class, () -> service.updateProfile(
                999, 999, new ProfileUpdateRequest(null, null)));
    }

    @Test
    void profileIgnoresRatingsForMissingMediaWhenComputingFavoriteGenre() {
        users.updateProfile(alice.id(), null, "horror");
        ratings.create(rating(alice.id(), 999, 5, 2));

        UserStatsResponse stats = service.getProfile(alice.id()).stats();

        assertEquals(1, stats.totalRatings());
        assertEquals(2, stats.likesReceived());
        assertEquals("horror", stats.favoriteGenre());
    }

    @Test
    void updateProfileRejectsEmailLongerThan200Characters() {
        String tooLongEmail = "a".repeat(190) + "@example.com";

        assertThrows(ValidationException.class, () -> service.updateProfile(
                alice.id(), alice.id(), new ProfileUpdateRequest(tooLongEmail, null)));
    }

    private Rating rating(long userId, long mediaId, int stars, int likeCount) {
        return new Rating(0, userId, mediaId, stars, null, true,
                TestFixtures.NOW, TestFixtures.NOW, likeCount);
    }
}
