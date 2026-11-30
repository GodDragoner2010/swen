package at.technikum.mrp.http.controller;

import at.technikum.mrp.http.HttpResponse;
import at.technikum.mrp.http.RequestContext;
import at.technikum.mrp.service.FavoriteService;
import at.technikum.mrp.service.UserService;

public final class UserController {
    private final UserService userService;
    private final FavoriteService favoriteService;

    public UserController(UserService userService, FavoriteService favoriteService) {
        this.userService = userService;
        this.favoriteService = favoriteService;
    }

    public HttpResponse favorites(RequestContext context) {
        long userId = context.pathLong("userId");
        userService.requireUser(userId);
        return HttpResponse.ok(favoriteService.list(userId));
    }
}
