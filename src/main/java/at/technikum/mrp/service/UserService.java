package at.technikum.mrp.service;

import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.dto.ProfileUpdateRequest;
import at.technikum.mrp.dto.UserProfileResponse;
import at.technikum.mrp.dto.UserStatsResponse;
import at.technikum.mrp.persistence.FavoriteRepository;
import at.technikum.mrp.persistence.MediaRepository;
import at.technikum.mrp.persistence.RatingRepository;
import at.technikum.mrp.persistence.UserRepository;
import at.technikum.mrp.util.Format;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

public final class UserService {
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

    private final UserRepository users;
    private final RatingRepository ratings;
    private final FavoriteRepository favorites;
    private final MediaRepository media;

    public UserService(UserRepository users,
                       RatingRepository ratings,
                       FavoriteRepository favorites,
                       MediaRepository media) {
        this.users = users;
        this.ratings = ratings;
        this.favorites = favorites;
        this.media = media;
    }

    public User requireUser(long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }

    public UserProfileResponse getProfile(long userId) {
        User user = requireUser(userId);
        List<Rating> userRatings = ratings.findByUser(userId);
        List<MediaEntry> allMedia = media.findAll();

        int mediaCreated = (int) allMedia.stream()
                .filter(entry -> entry.creatorId() == userId)
                .count();
        int likesReceived = userRatings.stream().mapToInt(Rating::likeCount).sum();
        double average = userRatings.isEmpty()
                ? 0.0
                : Format.round2(userRatings.stream().mapToInt(Rating::stars).average().orElse(0.0));

        UserStatsResponse stats = new UserStatsResponse(
                userRatings.size(),
                average,
                favoriteGenre(user, userRatings, allMedia),
                favorites.findByUser(userId).size(),
                mediaCreated,
                likesReceived
        );

        return new UserProfileResponse(
                user.id(),
                user.username(),
                user.email(),
                user.favoriteGenre(),
                Format.iso(user.createdAt()),
                stats
        );
    }

    public UserProfileResponse updateProfile(long requesterId, long userId, ProfileUpdateRequest request) {
        if (requesterId != userId) {
            throw new ForbiddenException("You may only update your own profile");
        }
        requireUser(userId);
        if (request == null) {
            throw new ValidationException("Request body is required");
        }
        String email = normalizeEmail(request.email());
        String favoriteGenre = normalizeFavoriteGenre(request.favoriteGenre());
        users.updateProfile(userId, email, favoriteGenre);
        return getProfile(userId);
    }

    private String favoriteGenre(User user, List<Rating> userRatings, List<MediaEntry> allMedia) {
        Map<Long, MediaEntry> mediaById = new HashMap<>();
        for (MediaEntry entry : allMedia) {
            mediaById.put(entry.id(), entry);
        }

        Map<String, Integer> counts = new HashMap<>();
        Map<String, String> display = new HashMap<>();
        for (Rating rating : userRatings) {
            MediaEntry entry = mediaById.get(rating.mediaId());
            if (entry == null) {
                continue;
            }
            for (String genre : entry.genres()) {
                String key = genre.toLowerCase(Locale.ROOT);
                counts.merge(key, 1, Integer::sum);
                display.putIfAbsent(key, genre);
            }
        }

        return counts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed()
                        .thenComparing(Map.Entry.comparingByKey()))
                .map(entry -> display.get(entry.getKey()))
                .findFirst()
                .orElse(user.favoriteGenre());
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        String normalized = email.trim();
        if (normalized.length() > 200 || !EMAIL_PATTERN.matcher(normalized).matches()) {
            throw new ValidationException("Email address is invalid");
        }
        return normalized;
    }

    private String normalizeFavoriteGenre(String favoriteGenre) {
        if (favoriteGenre == null || favoriteGenre.isBlank()) {
            return null;
        }
        String normalized = favoriteGenre.trim();
        if (normalized.length() > 80) {
            throw new ValidationException("Favorite genre must not exceed 80 characters");
        }
        return normalized;
    }
}
