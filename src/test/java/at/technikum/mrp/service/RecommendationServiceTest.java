package at.technikum.mrp.service;

import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.dto.RecommendationResponse;
import at.technikum.mrp.testutil.InMemoryFavoriteRepository;
import at.technikum.mrp.testutil.InMemoryMediaRepository;
import at.technikum.mrp.testutil.InMemoryRatingRepository;
import at.technikum.mrp.testutil.InMemoryUserRepository;
import at.technikum.mrp.testutil.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecommendationServiceTest {
    private InMemoryMediaRepository media;
    private InMemoryRatingRepository ratings;
    private InMemoryFavoriteRepository favorites;
    private RecommendationService service;
    private User alice;
    private User bob;
    private MediaEntry seed;
    private MediaEntry arrival;
    private MediaEntry office;

    @BeforeEach
    void setUp() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        media = new InMemoryMediaRepository();
        ratings = new InMemoryRatingRepository();
        favorites = new InMemoryFavoriteRepository();
        service = new RecommendationService(media, ratings, favorites, users, new MediaAssembler());
        alice = users.seed("alice");
        bob = users.seed("bob");
        seed = media.create(TestFixtures.media(0, "Interstellar", MediaType.MOVIE, 2014, 12,
                bob.id(), "sci-fi", "drama"));
        arrival = media.create(TestFixtures.media(0, "Arrival", MediaType.MOVIE, 2016, 12,
                bob.id(), "sci-fi", "drama"));
        office = media.create(TestFixtures.media(0, "The Office", MediaType.SERIES, 2005, 6,
                bob.id(), "comedy"));
    }

    @Test
    void genreRecommendationRanksSharedGenreCandidatesFirst() {
        rate(alice, seed, 5);

        List<RecommendationResponse> result = service.recommend(alice.id(), "genre");

        assertEquals(1, result.size());
        RecommendationResponse best = result.get(0);
        assertEquals("Arrival", best.media().title());
        assertTrue(best.sharedGenres().containsAll(List.of("sci-fi", "drama")));
        assertTrue(best.score() > 0);
        assertTrue(best.reason().contains("Shares genres"));
    }

    @Test
    void contentRecommendationUsesTypeAndAgeSimilarity() {
        rate(alice, seed, 5);

        List<RecommendationResponse> result = service.recommend(alice.id(), "content");

        assertEquals("Arrival", result.get(0).media().title());
        assertEquals(2, result.size());
    }

    @Test
    void excludesAlreadyRatedMedia() {
        rate(alice, seed, 5);
        MediaEntry alreadyRated = media.create(TestFixtures.media(0, "Rated", MediaType.MOVIE,
                2019, 12, bob.id(), "sci-fi"));
        rate(alice, alreadyRated, 2);

        List<RecommendationResponse> result = service.recommend(alice.id(), "content");

        assertFalse(result.stream().anyMatch(item -> item.media().id() == alreadyRated.id()));
        assertFalse(result.stream().anyMatch(item -> item.media().id() == seed.id()));
    }

    @Test
    void excludesMediaCreatedByTheUser() {
        rate(alice, seed, 5);
        MediaEntry own = media.create(TestFixtures.media(0, "My Movie", MediaType.MOVIE, 2020,
                12, alice.id(), "sci-fi"));

        List<RecommendationResponse> result = service.recommend(alice.id(), "content");

        assertFalse(result.stream().anyMatch(item -> item.media().id() == own.id()));
    }

    @Test
    void fallbackRecommendsTopRatedMediaWhenNoHighRatingsExist() {
        rate(alice, seed, 2);
        ratings.create(TestFixtures.rating(0, bob.id(), arrival.id(), 5, null, true));

        List<RecommendationResponse> result = service.recommend(alice.id(), null);

        assertFalse(result.isEmpty());
        assertEquals("Arrival", result.get(0).media().title());
        assertEquals(5.0, result.get(0).score());
        assertTrue(result.get(0).reason().contains("fallback"));
    }

    @Test
    void fallbackIsEmptyWhenNoCandidateHasRatings() {
        assertTrue(service.recommend(alice.id(), "content").isEmpty());
    }

    @Test
    void rejectsUnknownRecommendationType() {
        assertThrows(ValidationException.class, () -> service.recommend(alice.id(), "random"));
    }

    @Test
    void rejectsUnknownUser() {
        assertThrows(NotFoundException.class, () -> service.recommend(999, "genre"));
    }

    @Test
    void threeStarRatingDoesNotSeedPersonalisedRecommendations() {
        rate(alice, seed, 3);

        // No seeds -> fallback, and the unrated candidates are filtered out.
        assertTrue(service.recommend(alice.id(), "content").isEmpty());
    }

    @Test
    void fourStarRatingSeedsGenreRecommendations() {
        rate(alice, seed, 4);

        List<RecommendationResponse> result = service.recommend(alice.id(), "genre");

        assertEquals(1, result.size());
        assertEquals("Arrival", result.get(0).media().title());
    }

    @Test
    void normalizesTypeCaseWhitespaceAndBlankDefaultsToContent() {
        rate(alice, seed, 5);

        assertEquals(1, service.recommend(alice.id(), " GENRE ").size());

        // Blank type means "content", which also includes the comedy series.
        List<RecommendationResponse> blank = service.recommend(alice.id(), "  ");
        assertEquals(2, blank.size());
        assertTrue(blank.stream().anyMatch(item -> item.media().title().equals("The Office")));
    }

    @Test
    void limitsRecommendationsToTenResults() {
        rate(alice, seed, 5);
        for (int i = 1; i <= 12; i++) {
            media.create(TestFixtures.media(0, "Candidate %02d".formatted(i), MediaType.MOVIE,
                    2020, 12, bob.id(), "sci-fi"));
        }

        List<RecommendationResponse> result = service.recommend(alice.id(), "genre");

        assertEquals(10, result.size());
        assertTrue(result.stream().anyMatch(item -> item.media().title().equals("Candidate 01")));
        assertFalse(result.stream().anyMatch(item -> item.media().title().equals("Candidate 12")));
    }

    @Test
    void contentExcludesCandidatesWithZeroScore() {
        MediaEntry seedMedia = media.create(TestFixtures.media(0, "Young Movie", MediaType.MOVIE,
                2020, 0, bob.id(), "sci-fi"));
        rate(alice, seedMedia, 5);
        MediaEntry farCandidate = media.create(TestFixtures.media(0, "Far Series", MediaType.SERIES,
                2020, 21, bob.id(), "comedy"));

        List<RecommendationResponse> result = service.recommend(alice.id(), "content");

        assertTrue(result.stream().anyMatch(item -> item.media().title().equals("Arrival")));
        assertFalse(result.stream().anyMatch(item -> item.media().id() == farCandidate.id()));
    }

    @Test
    void fallbackPrefersHigherFavoriteCountWhenAveragesTie() {
        rate(alice, seed, 2);
        ratings.create(TestFixtures.rating(0, bob.id(), arrival.id(), 5, null, true));
        ratings.create(TestFixtures.rating(0, bob.id(), office.id(), 5, null, true));
        favorites.add(bob.id(), office.id());

        List<RecommendationResponse> result = service.recommend(alice.id(), null);

        assertEquals("The Office", result.get(0).media().title());
        assertEquals(1, result.get(0).media().favoriteCount());
        assertEquals("Arrival", result.get(1).media().title());
    }

    @Test
    void genreMatchingIgnoresCase() {
        MediaEntry upperSeed = media.create(TestFixtures.media(0, "Upper Seed", MediaType.MOVIE,
                2020, 12, bob.id(), "SCI-FI"));
        rate(alice, upperSeed, 5);
        MediaEntry lowerCandidate = media.create(TestFixtures.media(0, "Lower Candidate",
                MediaType.MOVIE, 2021, 12, bob.id(), "sci-fi"));

        List<RecommendationResponse> result = service.recommend(alice.id(), "genre");

        assertTrue(result.stream().anyMatch(item -> item.media().id() == lowerCandidate.id()
                && item.sharedGenres().equals(List.of("sci-fi"))));
    }

    private void rate(User user, MediaEntry entry, int stars) {
        ratings.create(TestFixtures.rating(0, user.id(), entry.id(), stars, null, true));
    }
}
