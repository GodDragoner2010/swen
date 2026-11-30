package at.technikum.mrp.http.controller;

import at.technikum.mrp.dto.MediaInput;
import at.technikum.mrp.dto.RatingInput;
import at.technikum.mrp.http.HttpResponse;
import at.technikum.mrp.http.RequestContext;
import at.technikum.mrp.service.FavoriteService;
import at.technikum.mrp.service.MediaService;
import at.technikum.mrp.service.RatingService;

public final class MediaController {
    private final MediaService mediaService;
    private final RatingService ratingService;
    private final FavoriteService favoriteService;

    public MediaController(MediaService mediaService, RatingService ratingService, FavoriteService favoriteService) {
        this.mediaService = mediaService;
        this.ratingService = ratingService;
        this.favoriteService = favoriteService;
    }

    public HttpResponse list(RequestContext context) {
        return HttpResponse.ok(mediaService.list());
    }

    public HttpResponse create(RequestContext context) {
        MediaInput input = context.body(MediaInput.class);
        return HttpResponse.created(mediaService.create(context.requireUserId(), input));
    }

    public HttpResponse get(RequestContext context) {
        return HttpResponse.ok(mediaService.get(context.pathLong("mediaId")));
    }

    public HttpResponse update(RequestContext context) {
        MediaInput input = context.body(MediaInput.class);
        return HttpResponse.ok(mediaService.update(
                context.requireUserId(),
                context.pathLong("mediaId"),
                input
        ));
    }

    public HttpResponse delete(RequestContext context) {
        mediaService.delete(context.requireUserId(), context.pathLong("mediaId"));
        return HttpResponse.noContent();
    }

    public HttpResponse rate(RequestContext context) {
        RatingInput input = context.body(RatingInput.class);
        return HttpResponse.created(ratingService.rate(
                context.requireUserId(),
                context.pathLong("mediaId"),
                input
        ));
    }

    public HttpResponse favorite(RequestContext context) {
        return HttpResponse.ok(favoriteService.add(
                context.requireUserId(),
                context.pathLong("mediaId")
        ));
    }

    public HttpResponse unfavorite(RequestContext context) {
        favoriteService.remove(context.requireUserId(), context.pathLong("mediaId"));
        return HttpResponse.noContent();
    }
}
