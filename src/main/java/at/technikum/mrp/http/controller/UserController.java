package at.technikum.mrp.http.controller;

import at.technikum.mrp.dto.ProfileUpdateRequest;
import at.technikum.mrp.http.HttpResponse;
import at.technikum.mrp.http.RequestContext;
import at.technikum.mrp.service.FavoriteService;
import at.technikum.mrp.service.ForbiddenException;
import at.technikum.mrp.service.RatingService;
import at.technikum.mrp.service.RecommendationService;
import at.technikum.mrp.service.UserService;

public final class UserController {
    private final UserService userService;
    private final RatingService ratingService;
    private final FavoriteService favoriteService;
    private final RecommendationService recommendationService;

    public UserController(UserService userService,
                          RatingService ratingService,
                          FavoriteService favoriteService,
                          RecommendationService recommendationService) {
        this.userService = userService;
        this.ratingService = ratingService;
        this.favoriteService = favoriteService;
        this.recommendationService = recommendationService;
    }

    public HttpResponse profile(RequestContext context) {
        return HttpResponse.ok(userService.getProfile(context.pathLong("userId")));
    }

    public HttpResponse updateProfile(RequestContext context) {
        ProfileUpdateRequest request = context.body(ProfileUpdateRequest.class);
        return HttpResponse.ok(userService.updateProfile(
                context.requireUserId(),
                context.pathLong("userId"),
                request
        ));
    }

    public HttpResponse ratings(RequestContext context) {
        long userId = context.pathLong("userId");
        userService.requireUser(userId);
        return HttpResponse.ok(ratingService.history(userId, context.requireUserId()));
    }

    public HttpResponse favorites(RequestContext context) {
        long userId = context.pathLong("userId");
        userService.requireUser(userId);
        return HttpResponse.ok(favoriteService.list(userId));
    }

    public HttpResponse recommendations(RequestContext context) {
        long userId = context.pathLong("userId");
        long requesterId = context.requireUserId();
        if (requesterId != userId) {
            throw new ForbiddenException("You may only request your own recommendations");
        }
        userService.requireUser(userId);
        return HttpResponse.ok(recommendationService.recommend(userId, context.query("type")));
    }
}
