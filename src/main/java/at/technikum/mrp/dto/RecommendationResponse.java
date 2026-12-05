package at.technikum.mrp.dto;

import java.util.List;

public record RecommendationResponse(
        MediaSummaryResponse media,
        double score,
        List<String> sharedGenres,
        String reason
) {
}
