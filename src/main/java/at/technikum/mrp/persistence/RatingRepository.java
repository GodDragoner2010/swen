package at.technikum.mrp.persistence;

import at.technikum.mrp.domain.Rating;

import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface RatingRepository {
    Rating create(Rating rating);

    void update(Rating rating);

    Optional<Rating> findById(long id);

    Optional<Rating> findByUserAndMedia(long userId, long mediaId);

    List<Rating> findByUser(long userId);

    List<Rating> findAll();

    /**
     * Adds a like by the given user. Returns {@code false} when the user has
     * already liked the rating (at most one like per user per rating).
     */
    boolean addLike(long ratingId, long userId);

    void delete(long id);

    Set<Long> ratedMediaIdsByUser(long userId);
}
