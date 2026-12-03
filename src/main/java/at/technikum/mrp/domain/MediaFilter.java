package at.technikum.mrp.domain;

public record MediaFilter(
        String title,
        String genre,
        MediaType mediaType,
        Integer releaseYear,
        Integer ageRestriction,
        Double minRating,
        SortBy sortBy
) {
    public static MediaFilter empty() {
        return new MediaFilter(null, null, null, null, null, null, SortBy.TITLE);
    }
}
