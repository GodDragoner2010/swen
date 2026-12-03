package at.technikum.mrp.service;

import at.technikum.mrp.domain.Favorite;
import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.dto.MediaDetailResponse;
import at.technikum.mrp.dto.MediaSummaryResponse;
import at.technikum.mrp.dto.RatingHistoryResponse;
import at.technikum.mrp.dto.RatingResponse;
import at.technikum.mrp.util.Format;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Converts {@link MediaEntry} domain objects into the read DTOs.
 */
public final class MediaAssembler {

    public MediaSummaryResponse summary(MediaEntry media) {
        return summary(media, List.of(), 0, false);
    }

    public MediaSummaryResponse summary(MediaEntry media,
                                        List<Rating> ratings,
                                        int favoriteCount,
                                        boolean favorite) {
        return new MediaSummaryResponse(
                media.id(),
                media.title(),
                media.description(),
                media.mediaType().jsonValue(),
                media.releaseYear(),
                media.genres(),
                media.ageRestriction(),
                media.creatorId(),
                media.creatorUsername(),
                Format.iso(media.createdAt()),
                averageScore(ratings),
                ratings.size(),
                favoriteCount,
                favorite
        );
    }

    public List<MediaSummaryResponse> summaries(List<MediaEntry> media,
                                                List<Rating> allRatings,
                                                List<Favorite> allFavorites,
                                                long viewerId) {
        Map<Long, List<Rating>> ratingsByMedia = allRatings.stream()
                .collect(Collectors.groupingBy(Rating::mediaId));
        Map<Long, Long> favoriteCounts = allFavorites.stream()
                .collect(Collectors.groupingBy(Favorite::mediaId, Collectors.counting()));
        Set<Long> viewerFavorites = viewerId <= 0
                ? Set.of()
                : allFavorites.stream()
                .filter(favorite -> favorite.userId() == viewerId)
                .map(Favorite::mediaId)
                .collect(Collectors.toSet());

        return media.stream()
                .map(entry -> summary(
                        entry,
                        ratingsByMedia.getOrDefault(entry.id(), List.of()),
                        favoriteCounts.getOrDefault(entry.id(), 0L).intValue(),
                        viewerFavorites.contains(entry.id())))
                .toList();
    }

    public MediaDetailResponse detail(MediaEntry media) {
        return new MediaDetailResponse(
                media.id(),
                media.title(),
                media.description(),
                media.mediaType().jsonValue(),
                media.releaseYear(),
                media.genres(),
                media.ageRestriction(),
                media.creatorId(),
                media.creatorUsername(),
                Format.iso(media.createdAt()),
                0.0,
                0,
                0,
                false,
                List.of()
        );
    }

    public RatingResponse ratingResponse(Rating rating, MediaEntry media, long viewerId, boolean likedByMe) {
        return new RatingResponse(
                rating.id(),
                rating.mediaId(),
                media == null ? null : media.title(),
                rating.userId(),
                rating.stars(),
                rating.commentVisibleTo(viewerId) ? rating.comment() : null,
                rating.commentConfirmed(),
                Format.iso(rating.createdAt()),
                Format.iso(rating.updatedAt()),
                rating.likeCount(),
                likedByMe
        );
    }

    public RatingHistoryResponse ratingHistory(Rating rating, MediaEntry media, long viewerId) {
        return new RatingHistoryResponse(
                rating.id(),
                rating.mediaId(),
                media == null ? null : media.title(),
                media == null ? null : media.mediaType().jsonValue(),
                rating.stars(),
                rating.commentVisibleTo(viewerId) ? rating.comment() : null,
                rating.commentConfirmed(),
                Format.iso(rating.createdAt()),
                Format.iso(rating.updatedAt()),
                rating.likeCount()
        );
    }

    public static double averageScore(List<Rating> ratings) {
        if (ratings == null || ratings.isEmpty()) {
            return 0.0;
        }
        return Format.round2(ratings.stream().mapToInt(Rating::stars).average().orElse(0.0));
    }

    public Map<Long, Double> averageScores(List<Rating> ratings) {
        return ratings.stream()
                .collect(Collectors.groupingBy(Rating::mediaId,
                        Collectors.collectingAndThen(
                                Collectors.toList(),
                                MediaAssembler::averageScore)));
    }
}
