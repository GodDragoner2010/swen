package at.technikum.mrp.service;

import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.dto.MediaSummaryResponse;
import at.technikum.mrp.dto.RecommendationResponse;
import at.technikum.mrp.persistence.FavoriteRepository;
import at.technikum.mrp.persistence.MediaRepository;
import at.technikum.mrp.persistence.RatingRepository;
import at.technikum.mrp.persistence.UserRepository;
import at.technikum.mrp.util.Format;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Builds personalised recommendations from the user's highly rated media.
 *
 * <p>Ratings with 4 or 5 stars are seeds. Candidates are media the user has
 * neither rated nor created. Each candidate is scored from shared genres,
 * media-type match, age-restriction similarity, average score and favorites;
 * the {@code type} parameter ({@code genre} or {@code content}) selects the
 * weighting. Users without seeds receive the top-rated media as a fallback.
 */
public final class RecommendationService {
    private static final int SEED_STARS = 4;
    private static final int MAX_RESULTS = 10;
    private static final int MAX_AGE_DISTANCE = 21;

    private final MediaRepository media;
    private final RatingRepository ratings;
    private final FavoriteRepository favorites;
    private final UserRepository users;
    private final MediaAssembler assembler;

    public RecommendationService(MediaRepository media,
                                 RatingRepository ratings,
                                 FavoriteRepository favorites,
                                 UserRepository users,
                                 MediaAssembler assembler) {
        this.media = media;
        this.ratings = ratings;
        this.favorites = favorites;
        this.users = users;
        this.assembler = assembler;
    }

    public List<RecommendationResponse> recommend(long userId, String rawType) {
        users.findById(userId).orElseThrow(() -> new NotFoundException("User not found"));
        String type = normalizeType(rawType);

        List<Rating> userRatings = ratings.findByUser(userId);
        List<Rating> seeds = userRatings.stream()
                .filter(rating -> rating.stars() >= SEED_STARS)
                .toList();

        List<MediaEntry> allMedia = media.findAll();
        Map<Long, MediaEntry> mediaById = new HashMap<>();
        for (MediaEntry entry : allMedia) {
            mediaById.put(entry.id(), entry);
        }

        Set<Long> ratedMediaIds = ratings.ratedMediaIdsByUser(userId);
        List<MediaEntry> candidates = allMedia.stream()
                .filter(entry -> !ratedMediaIds.contains(entry.id()))
                .filter(entry -> entry.creatorId() != userId)
                .toList();
        List<MediaSummaryResponse> summaries = assembler.summaries(
                candidates, ratings.findAll(), favorites.findAll(), userId);

        if (seeds.isEmpty()) {
            return fallback(summaries);
        }

        Set<String> seedGenres = new HashSet<>();
        Set<MediaType> seedTypes = new HashSet<>();
        List<Integer> seedAges = new ArrayList<>();
        for (Rating seed : seeds) {
            MediaEntry seedMedia = mediaById.get(seed.mediaId());
            if (seedMedia == null) {
                continue;
            }
            seedMedia.genres().forEach(genre -> seedGenres.add(genre.toLowerCase(Locale.ROOT)));
            seedTypes.add(seedMedia.mediaType());
            seedAges.add(seedMedia.ageRestriction());
        }

        List<RecommendationResponse> scored = new ArrayList<>();
        for (MediaSummaryResponse summary : summaries) {
            MediaEntry entry = mediaById.get(summary.id());
            if (entry == null) {
                continue;
            }
            List<String> sharedGenres = entry.genres().stream()
                    .filter(genre -> seedGenres.contains(genre.toLowerCase(Locale.ROOT)))
                    .toList();
            if ("genre".equals(type) && sharedGenres.isEmpty()) {
                continue;
            }
            boolean typeMatch = seedTypes.contains(entry.mediaType());
            double ageSimilarity = seedAges.stream()
                    .mapToDouble(age -> 1.0 - Math.min(MAX_AGE_DISTANCE,
                            Math.abs(entry.ageRestriction() - age)) / (double) MAX_AGE_DISTANCE)
                    .max()
                    .orElse(0.0);
            double quality = summary.averageScore() / 5.0;
            double popularity = Math.min(summary.favoriteCount(), 10) / 10.0;

            double score;
            if ("genre".equals(type)) {
                score = 3.0 * sharedGenres.size()
                        + 0.5 * (typeMatch ? 1 : 0)
                        + 0.5 * ageSimilarity
                        + 0.5 * quality
                        + 0.2 * popularity;
            } else {
                score = 1.0 * sharedGenres.size()
                        + 2.0 * (typeMatch ? 1 : 0)
                        + 1.5 * ageSimilarity
                        + 0.5 * quality
                        + 0.2 * popularity;
            }
            if (score <= 0.0) {
                continue;
            }
            scored.add(new RecommendationResponse(
                    summary,
                    Format.round2(score),
                    sharedGenres,
                    reason(type, sharedGenres, typeMatch)
            ));
        }

        scored.sort(Comparator.comparingDouble(RecommendationResponse::score).reversed()
                .thenComparing(Comparator.comparingDouble(
                        (RecommendationResponse response) -> response.media().averageScore()).reversed())
                .thenComparing(response -> response.media().title(), String.CASE_INSENSITIVE_ORDER));
        return scored.stream().limit(MAX_RESULTS).toList();
    }

    private List<RecommendationResponse> fallback(List<MediaSummaryResponse> summaries) {
        return summaries.stream()
                .filter(summary -> summary.ratingCount() > 0)
                .sorted(Comparator.comparingDouble(MediaSummaryResponse::averageScore).reversed()
                        .thenComparing(Comparator.comparingInt(
                                MediaSummaryResponse::favoriteCount).reversed())
                        .thenComparing(MediaSummaryResponse::title, String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_RESULTS)
                .map(summary -> new RecommendationResponse(
                        summary,
                        summary.averageScore(),
                        List.of(),
                        "Top-rated fallback: rate media with 4 or 5 stars to receive personalised recommendations"
                ))
                .toList();
    }

    private String reason(String type, List<String> sharedGenres, boolean typeMatch) {
        if ("genre".equals(type)) {
            return "Shares genres with your highly rated media: " + String.join(", ", sharedGenres);
        }
        if (!sharedGenres.isEmpty()) {
            return "Shares genres with your highly rated media: " + String.join(", ", sharedGenres)
                    + (typeMatch ? "; same media type" : "");
        }
        if (typeMatch) {
            return "Same media type and a similar age restriction as your highly rated media";
        }
        return "Similar age restriction and strong average score";
    }

    private String normalizeType(String rawType) {
        if (rawType == null || rawType.isBlank()) {
            return "content";
        }
        String type = rawType.trim().toLowerCase(Locale.ROOT);
        if (!type.equals("genre") && !type.equals("content")) {
            throw new ValidationException("Recommendation type must be 'genre' or 'content'");
        }
        return type;
    }
}
