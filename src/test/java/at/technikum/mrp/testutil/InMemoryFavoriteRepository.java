package at.technikum.mrp.testutil;

import at.technikum.mrp.domain.Favorite;
import at.technikum.mrp.persistence.FavoriteRepository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class InMemoryFavoriteRepository implements FavoriteRepository {
    private final Map<Long, Map<Long, Favorite>> byUser = new LinkedHashMap<>();
    private long sequence = 0;

    @Override
    public boolean add(long userId, long mediaId) {
        Map<Long, Favorite> favorites = byUser.computeIfAbsent(userId, ignored -> new LinkedHashMap<>());
        if (favorites.containsKey(mediaId)) {
            return false;
        }
        favorites.put(mediaId, new Favorite(userId, mediaId, TestFixtures.NOW.plusSeconds(sequence++)));
        return true;
    }

    @Override
    public void remove(long userId, long mediaId) {
        Map<Long, Favorite> favorites = byUser.get(userId);
        if (favorites != null) {
            favorites.remove(mediaId);
        }
    }

    @Override
    public boolean exists(long userId, long mediaId) {
        return byUser.getOrDefault(userId, Map.of()).containsKey(mediaId);
    }

    @Override
    public List<Favorite> findAll() {
        List<Favorite> result = new ArrayList<>();
        byUser.values().forEach(favorites -> result.addAll(favorites.values()));
        return result;
    }

    @Override
    public List<Favorite> findByUser(long userId) {
        return new ArrayList<>(byUser.getOrDefault(userId, Map.of()).values());
    }
}
