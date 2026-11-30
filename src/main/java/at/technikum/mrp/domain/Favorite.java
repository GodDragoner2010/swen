package at.technikum.mrp.domain;

import java.time.Instant;

public record Favorite(
        long userId,
        long mediaId,
        Instant createdAt
) {
}
