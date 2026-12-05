package at.technikum.mrp.testutil;

import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.persistence.RatingRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class InMemoryRatingRepository implements RatingRepository {
    private final Map<Long, Rating> byId = new LinkedHashMap<>();
    private final Set<String> likes = new HashSet<>();
    private long nextId = 1;

    @Override
    public Rating create(Rating rating) {
        Rating saved = rating.withId(nextId++);
        byId.put(saved.id(), saved);
        return saved;
    }

    @Override
    public List<Rating> findByUser(long userId) {
        return byId.values().stream()
                .filter(rating -> rating.userId() == userId)
                .sorted(Comparator.comparing(Rating::createdAt).reversed())
                .toList();
    }

    @Override
    public List<Rating> findAll() {
        return new ArrayList<>(byId.values());
    }

    @Override
    public boolean addLike(long ratingId, long userId) {
        Rating rating = byId.get(ratingId);
        if (rating == null || !likes.add(ratingId + ":" + userId)) {
            return false;
        }
        byId.put(ratingId, rating.withLikeCount(rating.likeCount() + 1));
        return true;
    }

    @Override
    public void delete(long id) {
        byId.remove(id);
        likes.removeIf(key -> key.startsWith(id + ":"));
    }

    @Override
    public Optional<Rating> findByUserAndMedia(long userId, long mediaId) {
        return byId.values().stream()
                .filter(rating -> rating.userId() == userId && rating.mediaId() == mediaId)
                .findFirst();
    }

    @Override
    public Optional<Rating> findById(long id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public void update(Rating rating) {
        byId.put(rating.id(), rating);
    }

    @Override
    public Set<Long> ratedMediaIdsByUser(long userId) {
        Set<Long> result = new HashSet<>();
        for (Rating rating : byId.values()) {
            if (rating.userId() == userId) {
                result.add(rating.mediaId());
            }
        }
        return result;
    }
}
