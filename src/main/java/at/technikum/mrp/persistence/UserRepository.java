package at.technikum.mrp.persistence;

import at.technikum.mrp.domain.User;

import java.util.List;
import java.util.Optional;

public interface UserRepository {
    User create(User user);

    Optional<User> findById(long id);

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    void updateProfile(long id, String email, String favoriteGenre);

    List<User> findAll();
}
