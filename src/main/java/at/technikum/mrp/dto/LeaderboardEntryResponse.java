package at.technikum.mrp.dto;

public record LeaderboardEntryResponse(
        int rank,
        long userId,
        String username,
        int ratingCount,
        double averageScore
) {
}
