package at.technikum.mrp.persistence;

import at.technikum.mrp.domain.Favorite;

import java.util.List;

public interface FavoriteRepository {
    /**
     * Adds a favorite. Returns {@code false} when the user has already
     * favorited the media entry (at most one favorite per user per media).
     */
    boolean add(long userId, long mediaId);

    void remove(long userId, long mediaId);

    boolean exists(long userId, long mediaId);

    List<Favorite> findAll();

    List<Favorite> findByUser(long userId);
}
