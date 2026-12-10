package at.technikum.mrp.service;

import at.technikum.mrp.domain.Favorite;
import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.dto.MediaSummaryResponse;
import at.technikum.mrp.dto.RatingHistoryResponse;
import at.technikum.mrp.dto.RatingResponse;
import at.technikum.mrp.testutil.TestFixtures;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaAssemblerTest {
    private final MediaAssembler assembler = new MediaAssembler();
    private final MediaEntry arrival = TestFixtures.media(1, "Arrival", MediaType.MOVIE, 2016, 12, 7, "sci-fi");
    private final MediaEntry dune = TestFixtures.media(2, "Dune", MediaType.MOVIE, 2021, 12, 7, "sci-fi");

    @Test
    void summaryComputesRoundedAverageAndCounts() {
        MediaSummaryResponse summary = assembler.summary(arrival, List.of(
                rating(arrival.id(), 10, 5, null, true),
                rating(arrival.id(), 11, 4, null, true),
                rating(arrival.id(), 12, 4, null, true)), 2, true);

        assertEquals("Arrival", summary.title());
        assertEquals("movie", summary.mediaType());
        assertEquals(4.33, summary.averageScore());
        assertEquals(3, summary.ratingCount());
        assertEquals(2, summary.favoriteCount());
        assertTrue(summary.favorite());
    }

    @Test
    void averageScoreIsZeroForEmptyAndNullRatings() {
        assertEquals(0.0, MediaAssembler.averageScore(List.of()));
        assertEquals(0.0, MediaAssembler.averageScore(null));
        assertEquals(0.0, assembler.summary(arrival).averageScore());
        assertEquals(0, assembler.summary(arrival).ratingCount());
    }

    @Test
    void summariesGroupAggregatesPerMediaAndMarkOnlyViewerFavorites() {
        List<Rating> ratings = List.of(
                rating(arrival.id(), 10, 5, null, true),
                rating(arrival.id(), 11, 4, null, true),
                rating(dune.id(), 10, 2, null, true));
        List<Favorite> favorites = List.of(
                new Favorite(7, arrival.id(), TestFixtures.NOW),
                new Favorite(8, arrival.id(), TestFixtures.NOW),
                new Favorite(8, dune.id(), TestFixtures.NOW));

        List<MediaSummaryResponse> summaries = assembler.summaries(
                List.of(arrival, dune), ratings, favorites, 7);

        assertEquals(4.5, summaries.get(0).averageScore());
        assertEquals(2, summaries.get(0).ratingCount());
        assertEquals(2, summaries.get(0).favoriteCount());
        assertTrue(summaries.get(0).favorite());
        assertEquals(2.0, summaries.get(1).averageScore());
        assertEquals(1, summaries.get(1).ratingCount());
        assertEquals(1, summaries.get(1).favoriteCount());
        assertFalse(summaries.get(1).favorite());
    }

    @Test
    void summariesForAnonymousViewerCountFavoritesButMarkNone() {
        List<Favorite> favorites = List.of(new Favorite(7, arrival.id(), TestFixtures.NOW));

        List<MediaSummaryResponse> summaries = assembler.summaries(
                List.of(arrival), List.of(), favorites, 0);

        assertEquals(1, summaries.get(0).favoriteCount());
        assertFalse(summaries.get(0).favorite());
    }

    @Test
    void ratingResponseAppliesCommentVisibilityAndLikeFlag() {
        Rating unconfirmed = new Rating(5, 10, arrival.id(), 5, "Great", false,
                TestFixtures.NOW, TestFixtures.NOW, 3);

        RatingResponse forOtherViewer = assembler.ratingResponse(unconfirmed, arrival, 99, true);
        RatingResponse forAuthor = assembler.ratingResponse(unconfirmed, arrival, 10, false);
        RatingResponse confirmedForOther = assembler.ratingResponse(
                new Rating(5, 10, arrival.id(), 5, "Great", true,
                        TestFixtures.NOW, TestFixtures.NOW, 3),
                arrival, 99, false);

        assertNull(forOtherViewer.comment());
        assertFalse(forOtherViewer.commentConfirmed());
        assertTrue(forOtherViewer.likedByMe());
        assertEquals(3, forOtherViewer.likeCount());
        assertEquals("Arrival", forOtherViewer.mediaTitle());
        assertEquals("Great", forAuthor.comment());
        assertFalse(forAuthor.likedByMe());
        assertEquals("Great", confirmedForOther.comment());
    }

    @Test
    void ratingResponsesTolerateMissingMediaEntry() {
        Rating rating = rating(999, 10, 4, "Nice", true);

        RatingResponse response = assembler.ratingResponse(rating, null, 10, false);
        RatingHistoryResponse history = assembler.ratingHistory(rating, null, 10);

        assertNull(response.mediaTitle());
        assertEquals(999, response.mediaId());
        assertNull(history.mediaTitle());
        assertNull(history.mediaType());
        assertEquals(4, history.stars());
    }

    private Rating rating(long mediaId, long userId, int stars, String comment, boolean confirmed) {
        return TestFixtures.rating(0, userId, mediaId, stars, comment, confirmed);
    }
}
