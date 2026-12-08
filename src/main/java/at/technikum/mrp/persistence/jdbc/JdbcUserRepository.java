package at.technikum.mrp.persistence.jdbc;

import at.technikum.mrp.domain.User;
import at.technikum.mrp.persistence.Database;
import at.technikum.mrp.persistence.UserRepository;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public final class JdbcUserRepository implements UserRepository {
    private final Database database;

    public JdbcUserRepository(Database database) {
        this.database = database;
    }

    @Override
    public User create(User user) {
        return database.inTransaction(connection -> {
            String sql = """
                    INSERT INTO users (username, password_hash, password_salt, email, favorite_genre, created_at)
                    VALUES (?, ?, ?, ?, ?, ?)
                    RETURNING id
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, user.username());
                statement.setString(2, user.passwordHash());
                statement.setString(3, user.passwordSalt());
                statement.setString(4, user.email());
                statement.setString(5, user.favoriteGenre());
                statement.setTimestamp(6, Timestamp.from(user.createdAt()));
                try (ResultSet result = statement.executeQuery()) {
                    result.next();
                    return user.withId(result.getLong("id"));
                }
            }
        });
    }

    @Override
    public Optional<User> findById(long id) {
        return database.read(connection -> {
            String sql = """
                    SELECT id, username, password_hash, password_salt, email, favorite_genre, created_at
                    FROM users WHERE id = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, id);
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(new User(
                            result.getLong("id"),
                            result.getString("username"),
                            result.getString("password_hash"),
                            result.getString("password_salt"),
                            result.getString("email"),
                            result.getString("favorite_genre"),
                            result.getTimestamp("created_at").toInstant()
                    ));
                }
            }
        });
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return database.read(connection -> {
            String sql = """
                    SELECT id, username, password_hash, password_salt, email, favorite_genre, created_at
                    FROM users WHERE username = ?
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setString(1, username);
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        return Optional.empty();
                    }
                    return Optional.of(new User(
                            result.getLong("id"),
                            result.getString("username"),
                            result.getString("password_hash"),
                            result.getString("password_salt"),
                            result.getString("email"),
                            result.getString("favorite_genre"),
                            result.getTimestamp("created_at").toInstant()
                    ));
                }
            }
        });
    }

    @Override
    public void updateProfile(long id, String email, String favoriteGenre) {
        database.inTransaction(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE users SET email = ?, favorite_genre = ? WHERE id = ?")) {
                statement.setString(1, email);
                statement.setString(2, favoriteGenre);
                statement.setLong(3, id);
                statement.executeUpdate();
            }
            return null;
        });
    }

    @Override
    public List<User> findAll() {
        return database.read(connection -> {
            List<User> users = new ArrayList<>();
            String sql = """
                    SELECT id, username, password_hash, password_salt, email, favorite_genre, created_at
                    FROM users ORDER BY id
                    """;
            try (PreparedStatement statement = connection.prepareStatement(sql);
                 ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    users.add(new User(
                            result.getLong("id"),
                            result.getString("username"),
                            result.getString("password_hash"),
                            result.getString("password_salt"),
                            result.getString("email"),
                            result.getString("favorite_genre"),
                            result.getTimestamp("created_at").toInstant()
                    ));
                }
            }
            return users;
        });
    }

    @Override
    public boolean existsByUsername(String username) {
        return database.read(connection -> {
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT 1 FROM users WHERE username = ?")) {
                statement.setString(1, username);
                try (ResultSet result = statement.executeQuery()) {
                    return result.next();
                }
            }
        });
    }
}
