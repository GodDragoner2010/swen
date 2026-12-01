package at.technikum.mrp.dto;

public record UserProfileResponse(
        long id,
        String username,
        String email,
        String favoriteGenre,
        String createdAt,
        UserStatsResponse stats
) {
}
