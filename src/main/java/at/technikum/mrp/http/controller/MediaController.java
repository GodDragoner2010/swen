package at.technikum.mrp.http.controller;

import at.technikum.mrp.domain.MediaFilter;
import at.technikum.mrp.domain.MediaType;
import at.technikum.mrp.domain.SortBy;
import at.technikum.mrp.dto.MediaInput;
import at.technikum.mrp.dto.RatingInput;
import at.technikum.mrp.http.HttpResponse;
import at.technikum.mrp.http.RequestContext;
import at.technikum.mrp.service.FavoriteService;
import at.technikum.mrp.service.MediaService;
import at.technikum.mrp.service.RatingService;
import at.technikum.mrp.service.ValidationException;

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
        String mediaTypeRaw = firstQuery(context, "mediaType", "type");
        MediaType mediaType = mediaTypeRaw == null
                ? null
                : MediaType.fromString(mediaTypeRaw)
                .orElseThrow(() -> new ValidationException("mediaType must be movie, series or game"));
        SortBy sortBy = SortBy.fromString(context.query("sortBy"))
                .orElseThrow(() -> new ValidationException("sortBy must be title, year or score"));
        MediaFilter filter = new MediaFilter(
                context.query("title"),
                context.query("genre"),
                mediaType,
                context.queryInt("releaseYear"),
                context.queryInt("ageRestriction"),
                minRating(context),
                sortBy
        );
        return HttpResponse.ok(mediaService.search(filter, context.viewerId()));
    }

    private static String firstQuery(RequestContext context, String primary, String alias) {
        String value = context.query(primary);
        return value != null ? value : context.query(alias);
    }

    private static Double minRating(RequestContext context) {
        Double rating = context.queryDouble("rating");
        if (rating != null) {
            return rating;
        }
        Double minRating = context.queryDouble("minRating");
        return minRating != null ? minRating : context.queryDouble("minAverageRating");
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
