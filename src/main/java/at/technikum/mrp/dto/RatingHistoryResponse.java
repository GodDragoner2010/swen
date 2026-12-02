package at.technikum.mrp.dto;

public record RatingHistoryResponse(
        long id,
        long mediaId,
        String mediaTitle,
        String mediaType,
        int stars,
        String comment,
        boolean commentConfirmed,
        String createdAt,
        String updatedAt,
        int likeCount
) {
}
