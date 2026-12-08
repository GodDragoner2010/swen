package at.technikum.mrp.testutil;

import at.technikum.mrp.domain.User;
import at.technikum.mrp.persistence.UserRepository;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class InMemoryUserRepository implements UserRepository {
    private final Map<Long, User> byId = new LinkedHashMap<>();
    private long nextId = 1;

    @Override
    public User create(User user) {
        User saved = user.withId(nextId++);
        byId.put(saved.id(), saved);
        return saved;
    }

    @Override
    public Optional<User> findById(long id) {
        return Optional.ofNullable(byId.get(id));
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return byId.values().stream()
                .filter(user -> user.username().equals(username))
                .findFirst();
    }

    @Override
    public void updateProfile(long id, String email, String favoriteGenre) {
        User user = byId.get(id);
        if (user != null) {
            byId.put(id, new User(
                    user.id(),
                    user.username(),
                    user.passwordHash(),
                    user.passwordSalt(),
                    email,
                    favoriteGenre,
                    user.createdAt()
            ));
        }
    }

    @Override
    public boolean existsByUsername(String username) {
        return findByUsername(username).isPresent();
    }

    @Override
    public List<User> findAll() {
        return new ArrayList<>(byId.values());
    }

    public User seed(String username) {
        return create(new User(
                0,
                username,
                "hash",
                "salt",
                null,
                null,
                TestFixtures.NOW
        ));
    }
}
