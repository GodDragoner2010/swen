package at.technikum.mrp.service;

import at.technikum.mrp.domain.Rating;
import at.technikum.mrp.domain.User;
import at.technikum.mrp.dto.LeaderboardEntryResponse;
import at.technikum.mrp.persistence.RatingRepository;
import at.technikum.mrp.persistence.UserRepository;
import at.technikum.mrp.util.Format;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class LeaderboardService {
    private final UserRepository users;
    private final RatingRepository ratings;

    public LeaderboardService(UserRepository users, RatingRepository ratings) {
        this.users = users;
        this.ratings = ratings;
    }

    public List<LeaderboardEntryResponse> leaderboard() {
        Map<Long, List<Rating>> ratingsByUser = new HashMap<>();
        for (Rating rating : ratings.findAll()) {
            ratingsByUser.computeIfAbsent(rating.userId(), ignored -> new ArrayList<>()).add(rating);
        }

        record Row(User user, int count, double average) {
        }

        List<Row> rows = new ArrayList<>();
        for (User user : users.findAll()) {
            List<Rating> userRatings = ratingsByUser.get(user.id());
            if (userRatings == null || userRatings.isEmpty()) {
                continue;
            }
            double average = Format.round2(
                    userRatings.stream().mapToInt(Rating::stars).average().orElse(0.0));
            rows.add(new Row(user, userRatings.size(), average));
        }

        rows.sort((left, right) -> {
            int byCount = Integer.compare(right.count(), left.count());
            if (byCount != 0) {
                return byCount;
            }
            int byAverage = Double.compare(right.average(), left.average());
            if (byAverage != 0) {
                return byAverage;
            }
            return left.user().username().compareToIgnoreCase(right.user().username());
        });

        List<LeaderboardEntryResponse> leaderboard = new ArrayList<>();
        int rank = 1;
        for (Row row : rows) {
            leaderboard.add(new LeaderboardEntryResponse(
                    rank++,
                    row.user().id(),
                    row.user().username(),
                    row.count(),
                    row.average()
            ));
        }
        return leaderboard;
    }
}
