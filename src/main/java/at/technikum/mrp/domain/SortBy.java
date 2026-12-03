package at.technikum.mrp.domain;

import java.util.Locale;
import java.util.Optional;

public enum SortBy {
    TITLE,
    YEAR,
    SCORE;

    public static Optional<SortBy> fromString(String value) {
        if (value == null) {
            return Optional.of(TITLE);
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        // "average" is accepted as an alias for sorting by average rating.
        if (normalized.equals("AVERAGE")) {
            return Optional.of(SCORE);
        }
        try {
            return Optional.of(SortBy.valueOf(normalized));
        } catch (IllegalArgumentException ex) {
            return Optional.empty();
        }
    }
}
