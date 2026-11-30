package at.technikum.mrp.persistence.jdbc;

import at.technikum.mrp.domain.Favorite;
import at.technikum.mrp.persistence.Database;
import at.technikum.mrp.persistence.FavoriteRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class JdbcFavoriteRepository implements FavoriteRepository {
    private final Database database;

    public JdbcFavoriteRepository(Database database) {
        this.database = database;
    }

    @Override
    public boolean add(long userId, long mediaId) {
        return database.inTransaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement("""
                    INSERT INTO favorites (user_id, media_id)
                    VALUES (?, ?)
                    ON CONFLICT DO NOTHING
                    """)) {
                statement.setLong(1, userId);
                statement.setLong(2, mediaId);
                return statement.executeUpdate() > 0;
            }
        });
    }

    @Override
    public void remove(long userId, long mediaId) {
        database.inTransaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "DELETE FROM favorites WHERE user_id = ? AND media_id = ?")) {
                statement.setLong(1, userId);
                statement.setLong(2, mediaId);
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public boolean exists(long userId, long mediaId) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT 1 FROM favorites WHERE user_id = ? AND media_id = ?")) {
                statement.setLong(1, userId);
                statement.setLong(2, mediaId);
                try (ResultSet result = statement.executeQuery()) {
                    return result.next();
                }
            }
        });
    }

    @Override
    public List<Favorite> findAll() {
        return database.read(connection -> {
            List<Favorite> favorites = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT user_id, media_id, created_at FROM favorites");
                 ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    favorites.add(map(result));
                }
            }
            return favorites;
        });
    }

    @Override
    public List<Favorite> findByUser(long userId) {
        return database.read(connection -> {
            List<Favorite> favorites = new ArrayList<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT user_id, media_id, created_at FROM favorites WHERE user_id = ? ORDER BY created_at DESC")) {
                statement.setLong(1, userId);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        favorites.add(map(result));
                    }
                }
            }
            return favorites;
        });
    }

    private Favorite map(ResultSet result) throws SQLException {
        return new Favorite(
                result.getLong("user_id"),
                result.getLong("media_id"),
                result.getTimestamp("created_at").toInstant()
        );
    }
}
