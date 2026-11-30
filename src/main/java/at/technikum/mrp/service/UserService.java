package at.technikum.mrp.service;

import at.technikum.mrp.domain.User;
import at.technikum.mrp.persistence.UserRepository;

public final class UserService {
    private final UserRepository users;

    public UserService(UserRepository users) {
        this.users = users;
    }

    public User requireUser(long userId) {
        return users.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }
}
