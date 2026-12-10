package at.technikum.mrp.service;

import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.dto.MediaSummaryResponse;
import at.technikum.mrp.testutil.InMemoryFavoriteRepository;
import at.technikum.mrp.testutil.InMemoryMediaRepository;
import at.technikum.mrp.testutil.InMemoryRatingRepository;
import at.technikum.mrp.testutil.InMemoryUserRepository;
import at.technikum.mrp.testutil.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FavoriteServiceTest {
    private InMemoryFavoriteRepository favorites;
    private InMemoryRatingRepository ratings;
    private InMemoryMediaRepository media;
    private FavoriteService service;
    private User alice;
    private MediaEntry arrival;
    private MediaEntry dune;
    private MediaEntry comedy;

    @BeforeEach
    void setUp() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        media = new InMemoryMediaRepository();
        ratings = new InMemoryRatingRepository();
        favorites = new InMemoryFavoriteRepository();
        service = new FavoriteService(media, favorites, ratings, new MediaAssembler());
        alice = users.seed("alice");
        arrival = media.create(TestFixtures.media(0, "Arrival", MediaType.MOVIE, 2016, 12,
                alice.id(), "sci-fi"));
        dune = media.create(TestFixtures.media(0, "Dune", MediaType.MOVIE, 2021, 12,
                alice.id(), "sci-fi"));
        comedy = media.create(TestFixtures.media(0, "The Office", MediaType.SERIES, 2005, 6,
                alice.id(), "comedy"));
    }

    @Test
    void marksMediaAsFavoriteAndReturnsUpdatedSummary() {
        MediaSummaryResponse summary = service.add(alice.id(), arrival.id());

        assertTrue(summary.favorite());
        assertEquals(1, summary.favoriteCount());
        assertTrue(favorites.exists(alice.id(), arrival.id()));
    }

    @Test
    void addingTheSameFavoriteTwiceIsIdempotent() {
        service.add(alice.id(), arrival.id());
        service.add(alice.id(), arrival.id());

        assertEquals(1, favorites.findAll().size());
    }

    @Test
    void removesFavorite() {
        service.add(alice.id(), arrival.id());

        service.remove(alice.id(), arrival.id());

        assertFalse(favorites.exists(alice.id(), arrival.id()));
        assertTrue(service.list(alice.id()).isEmpty());
    }

    @Test
    void listsOnlyFavoritesOfTheRequestedUser() {
        service.add(alice.id(), arrival.id());
        service.add(alice.id(), comedy.id());

        List<MediaSummaryResponse> result = service.list(alice.id());
        Set<Long> ids = result.stream().map(MediaSummaryResponse::id).collect(Collectors.toSet());

        assertEquals(2, result.size());
        assertEquals(Set.of(arrival.id(), comedy.id()), ids);
        assertFalse(ids.contains(dune.id()));
        assertTrue(result.stream().allMatch(MediaSummaryResponse::favorite));
    }

    @Test
    void rejectsFavoriteForUnknownMedia() {
        assertThrows(NotFoundException.class, () -> service.add(alice.id(), 999));
    }

    @Test
    void rejectsRemoveForUnknownMedia() {
        assertThrows(NotFoundException.class, () -> service.remove(alice.id(), 999));
    }

    @Test
    void removingNonExistentFavoriteIsNoOp() {
        service.remove(alice.id(), arrival.id());

        assertFalse(favorites.exists(alice.id(), arrival.id()));
    }

    @Test
    void favoriteSummaryIncludesRatingAggregates() {
        ratings.create(new Rating(0, 42L, arrival.id(), 4, null, true,
                Instant.parse("2025-01-01T00:00:00Z"), Instant.parse("2025-01-01T00:00:00Z"), 0));
        ratings.create(new Rating(0, 43L, arrival.id(), 2, null, true,
                Instant.parse("2025-01-02T00:00:00Z"), Instant.parse("2025-01-02T00:00:00Z"), 0));

        MediaSummaryResponse summary = service.add(alice.id(), arrival.id());

        assertEquals(3.0, summary.averageScore());
        assertEquals(2, summary.ratingCount());
    }

    @Test
    void listSkipsFavoritesWhoseMediaWasDeleted() {
        service.add(alice.id(), arrival.id());
        service.add(alice.id(), comedy.id());
        media.delete(arrival.id());

        List<MediaSummaryResponse> result = service.list(alice.id());

        assertEquals(1, result.size());
        assertEquals(comedy.id(), result.get(0).id());
    }

    @Test
    void addCountsFavoritesFromOtherUsers() {
        favorites.add(42L, arrival.id());

        MediaSummaryResponse summary = service.add(alice.id(), arrival.id());

        assertEquals(2, summary.favoriteCount());
        assertTrue(summary.favorite());
    }

    @Test
    void removeOnlyAffectsTheRequestedUsersFavorite() {
        favorites.add(42L, arrival.id());
        service.add(alice.id(), arrival.id());

        service.remove(alice.id(), arrival.id());

        assertFalse(favorites.exists(alice.id(), arrival.id()));
        assertTrue(favorites.exists(42L, arrival.id()));
    }
}
