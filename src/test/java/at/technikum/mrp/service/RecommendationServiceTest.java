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
        InMemoryFavoriteRepository favorites = new InMemoryFavoriteRepository();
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

    private void rate(User user, MediaEntry entry, int stars) {
        ratings.create(TestFixtures.rating(0, user.id(), entry.id(), stars, null, true));
    }
}
