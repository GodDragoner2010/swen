package at.technikum.mrp.service;

import at.technikum.mrp.domain.MediaFilter;
import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.domain.SortBy;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.dto.MediaDetailResponse;
import at.technikum.mrp.dto.MediaInput;
import at.technikum.mrp.dto.MediaSummaryResponse;
import at.technikum.mrp.testutil.InMemoryFavoriteRepository;
import at.technikum.mrp.testutil.InMemoryMediaRepository;
import at.technikum.mrp.testutil.InMemoryRatingRepository;
import at.technikum.mrp.testutil.InMemoryUserRepository;
import at.technikum.mrp.testutil.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaSearchTest {
    private InMemoryRatingRepository ratings;
    private MediaService service;
    private User alice;
    private long inceptionId;
    private long interstellarId;
    private long officeId;

    @BeforeEach
    void setUp() {
        InMemoryUserRepository users = new InMemoryUserRepository();
        InMemoryMediaRepository media = new InMemoryMediaRepository();
        ratings = new InMemoryRatingRepository();
        InMemoryFavoriteRepository favorites = new InMemoryFavoriteRepository();
        service = new MediaService(media, ratings, favorites, users, new MediaAssembler());
        alice = users.seed("alice");

        inceptionId = create("Inception", MediaType.MOVIE, 2010, 12, List.of("sci-fi", "thriller")).id();
        interstellarId = create("Interstellar", MediaType.MOVIE, 2014, 12, List.of("sci-fi", "adventure")).id();
        officeId = create("The Office", MediaType.SERIES, 2005, 12, List.of("comedy")).id();
        create("Doom", MediaType.GAME, 2016, 18, List.of("action", "sci-fi"));

        rate(inceptionId, alice.id(), 5);
        rate(inceptionId, 999, 3); // Inception average 4.0
        rate(interstellarId, alice.id(), 5); // Interstellar average 5.0
        rate(officeId, alice.id(), 2); // The Office average 2.0
    }

    @Test
    void filtersByTitleSubstringCaseInsensitive() {
        assertEquals(List.of("Inception"), titles(search(filterTitle("inception"))));
        assertEquals(List.of("The Office"), titles(search(filterTitle("THE OFF"))));
        assertEquals(List.of(), titles(search(filterTitle("nonexistent"))));
    }

    @Test
    void filtersByGenreCaseInsensitiveExactMatch() {
        assertEquals(List.of("Doom", "Inception", "Interstellar"), titles(search(filterGenre("sci-fi"))));
        assertEquals(List.of("Doom", "Inception", "Interstellar"), titles(search(filterGenre("SCI-FI"))));
        assertEquals(List.of(), titles(search(filterGenre("sci")))); // partial genre does not match
    }

    @Test
    void genreFilterExcludesMediaWithoutThatGenre() {
        assertEquals(List.of("The Office"), titles(search(filterGenre("comedy"))));
    }

    @Test
    void filtersByMediaType() {
        assertEquals(List.of("The Office"), titles(search(filter(MediaType.SERIES, null, null, null))));
        assertEquals(List.of("Doom"), titles(search(filter(MediaType.GAME, null, null, null))));
    }

    @Test
    void filtersByReleaseYear() {
        assertEquals(List.of("Inception"), titles(search(filter(null, 2010, null, null))));
        assertEquals(List.of(), titles(search(filter(null, 1999, null, null))));
    }

    @Test
    void filtersByAgeRestriction() {
        assertEquals(List.of("Doom"), titles(search(filter(null, null, 18, null))));
        assertEquals(List.of("Inception", "Interstellar", "The Office"),
                titles(search(filter(null, null, 12, null))));
    }

    @Test
    void filtersByMinAverageRating() {
        assertEquals(List.of("Inception", "Interstellar"), titles(search(filter(null, null, null, 4.0))));
        assertEquals(List.of("Interstellar"), titles(search(filter(null, null, null, 4.5))));
        assertEquals(List.of("Inception", "Interstellar", "The Office"), titles(search(filter(null, null, null, 1.0))));
        // unrated media have average 0.0: excluded by a positive minimum, kept by zero/no minimum
        MediaFilter doomUnrated = new MediaFilter("Doom", null, null, null, null, 1.0, SortBy.TITLE);
        assertEquals(List.of(), titles(service.search(doomUnrated, alice.id())));
        assertEquals(4, service.search(filter(null, null, null, 0.0), alice.id()).size());
        assertEquals(4, service.search(filter(null, null, null, null), alice.id()).size());
    }

    @Test
    void combinesMultipleFilters() {
        MediaFilter filter = new MediaFilter("inception", "sci-fi", MediaType.MOVIE, 2010, 12, 3.0, SortBy.TITLE);
        assertEquals(List.of("Inception"), titles(service.search(filter, alice.id())));
    }

    @Test
    void sortsByTitleCaseInsensitiveByDefault() {
        assertEquals(List.of("Doom", "Inception", "Interstellar", "The Office"), titles(search(MediaFilter.empty())));
    }

    @Test
    void sortsByYearDescending() {
        assertEquals(List.of("Doom", "Interstellar", "Inception", "The Office"),
                titles(search(withSort(MediaFilter.empty(), SortBy.YEAR))));
    }

    @Test
    void sortsByAverageScoreDescending() {
        assertEquals(List.of("Interstellar", "Inception", "The Office", "Doom"),
                titles(search(withSort(MediaFilter.empty(), SortBy.SCORE))));
    }

    @Test
    void summariesIncludeAverageScore() {
        List<MediaSummaryResponse> result = search(filterTitle("Inception"));
        assertEquals(1, result.size());
        assertEquals(4.0, result.get(0).averageScore());
        assertEquals(2, result.get(0).ratingCount());
    }

    @Test
    void rejectsInvalidFilterValues() {
        assertThrows(ValidationException.class, () -> search(filter(null, 1000, null, null)));
        assertThrows(ValidationException.class, () -> search(filter(null, 1800, null, null)));
        assertThrows(ValidationException.class, () -> search(filter(null, null, 22, null)));
        assertThrows(ValidationException.class, () -> search(filter(null, null, -1, null)));
        assertThrows(ValidationException.class, () -> search(filter(null, null, null, -0.5)));
        assertThrows(ValidationException.class, () -> search(filter(null, null, null, 5.5)));
        assertThrows(ValidationException.class, () -> search(filterTitle("x".repeat(201))));
        assertThrows(ValidationException.class, () -> search(filterGenre("x".repeat(81))));
    }

    @Test
    void sortByParsingDefaultsAndRejectsUnknownValues() {
        assertEquals(Optional.of(SortBy.TITLE), SortBy.fromString(null));
        assertEquals(Optional.of(SortBy.TITLE), SortBy.fromString("title"));
        assertEquals(Optional.of(SortBy.YEAR), SortBy.fromString("year"));
        assertEquals(Optional.of(SortBy.SCORE), SortBy.fromString("score"));
        assertEquals(Optional.of(SortBy.SCORE), SortBy.fromString("average"));
        assertEquals(Optional.empty(), SortBy.fromString("bogus"));
    }

    @Test
    void nullFilterBehavesLikeEmptyFilter() {
        assertEquals(4, service.search(null, alice.id()).size());
    }

    @Test
    void unratedMediaSortLastWhenSortingByScore() {
        List<String> result = titles(search(withSort(MediaFilter.empty(), SortBy.SCORE)));
        assertEquals("Doom", result.get(result.size() - 1));
        assertTrue(result.contains("Inception"));
    }

    private List<MediaSummaryResponse> search(MediaFilter filter) {
        return service.search(filter, alice.id());
    }

    private static MediaFilter filterTitle(String title) {
        return new MediaFilter(title, null, null, null, null, null, SortBy.TITLE);
    }

    private static MediaFilter filterGenre(String genre) {
        return new MediaFilter(null, genre, null, null, null, null, SortBy.TITLE);
    }

    private static MediaFilter filter(MediaType mediaType, Integer releaseYear, Integer ageRestriction, Double minRating) {
        return new MediaFilter(null, null, mediaType, releaseYear, ageRestriction, minRating, SortBy.TITLE);
    }

    private static MediaFilter withSort(MediaFilter filter, SortBy sortBy) {
        return new MediaFilter(filter.title(), filter.genre(), filter.mediaType(), filter.releaseYear(),
                filter.ageRestriction(), filter.minRating(), sortBy);
    }

    private static List<String> titles(List<MediaSummaryResponse> result) {
        return result.stream().map(MediaSummaryResponse::title).toList();
    }

    private MediaDetailResponse create(String title, MediaType type, int year, int age, List<String> genres) {
        return service.create(alice.id(), new MediaInput(title, "Description", type.name(), year, genres, age));
    }

    private void rate(long mediaId, long userId, int stars) {
        ratings.create(new Rating(0, userId, mediaId, stars, null, true, TestFixtures.NOW, TestFixtures.NOW, 0));
    }
}
