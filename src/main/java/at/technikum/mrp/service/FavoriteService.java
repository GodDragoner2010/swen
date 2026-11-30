package at.technikum.mrp.service;

import at.technikum.mrp.domain.Favorite;
import at.technikum.mrp.domain.MediaEntry;
import at.technikum.mrp.dto.MediaSummaryResponse;
import at.technikum.mrp.persistence.FavoriteRepository;
import at.technikum.mrp.persistence.MediaRepository;
import at.technikum.mrp.persistence.RatingRepository;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FavoriteService {
    private final MediaRepository media;
    private final FavoriteRepository favorites;
    private final RatingRepository ratings;
    private final MediaAssembler assembler;

    public FavoriteService(MediaRepository media,
                           FavoriteRepository favorites,
                           RatingRepository ratings,
                           MediaAssembler assembler) {
        this.media = media;
        this.favorites = favorites;
        this.ratings = ratings;
        this.assembler = assembler;
    }

    public MediaSummaryResponse add(long userId, long mediaId) {
        MediaEntry entry = requireMedia(mediaId);
        favorites.add(userId, mediaId);
        return summary(entry, userId);
    }

    public void remove(long userId, long mediaId) {
        requireMedia(mediaId);
        favorites.remove(userId, mediaId);
    }

    public List<MediaSummaryResponse> list(long userId) {
        List<Favorite> userFavorites = favorites.findByUser(userId);
        Map<Long, MediaEntry> mediaById = new HashMap<>();
        for (MediaEntry entry : media.findAll()) {
            mediaById.put(entry.id(), entry);
        }
        List<MediaEntry> entries = new ArrayList<>();
        for (Favorite favorite : userFavorites) {
            MediaEntry entry = mediaById.get(favorite.mediaId());
            if (entry != null) {
                entries.add(entry);
            }
        }
        return assembler.summaries(entries, ratings.findAll(), favorites.findAll(), userId);
    }

    private MediaSummaryResponse summary(MediaEntry entry, long userId) {
        return assembler.summaries(List.of(entry), ratings.findAll(), favorites.findAll(), userId).get(0);
    }

    private MediaEntry requireMedia(long mediaId) {
        return media.findById(mediaId)
                .orElseThrow(() -> new NotFoundException("Media entry not found"));
    }
}
