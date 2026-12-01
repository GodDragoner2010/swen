package at.technikum.mrp.dto;

public record UserStatsResponse(
        int totalRatings,
        double averageRatingGiven,
        String favoriteGenre,
        int totalFavorites,
        int mediaCreated,
        int likesReceived
) {
}
