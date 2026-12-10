package at.technikum.mrp.service;

import at.technikum.mrp.domain.User;
import at.technikum.mrp.dto.LeaderboardEntryResponse;
import at.technikum.mrp.testutil.InMemoryRatingRepository;
import at.technikum.mrp.testutil.InMemoryUserRepository;
import at.technikum.mrp.testutil.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LeaderboardServiceTest {
    private InMemoryRatingRepository ratings;
    private InMemoryUserRepository users;
    private LeaderboardService service;
    private User alice;
    private User bob;
    private User carol;
    private User dave;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        ratings = new InMemoryRatingRepository();
        service = new LeaderboardService(users, ratings);
        alice = users.seed("alice");
        bob = users.seed("bob");
        carol = users.seed("carol");
        dave = users.seed("dave");
    }

    @Test
    void sortsByRatingCountThenAverageRating() {
        ratings.create(TestFixtures.rating(0, alice.id(), 1, 5, null, true));
        ratings.create(TestFixtures.rating(0, alice.id(), 2, 4, null, true));
        ratings.create(TestFixtures.rating(0, bob.id(), 1, 5, null, true));
        ratings.create(TestFixtures.rating(0, bob.id(), 2, 5, null, true));
        ratings.create(TestFixtures.rating(0, carol.id(), 3, 3, null, true));

        List<LeaderboardEntryResponse> leaderboard = service.leaderboard();

        assertEquals(3, leaderboard.size());
        assertEquals("bob", leaderboard.get(0).username());
        assertEquals(1, leaderboard.get(0).rank());
        assertEquals(5.0, leaderboard.get(0).averageScore());
        assertEquals("alice", leaderboard.get(1).username());
        assertEquals("carol", leaderboard.get(2).username());
        assertEquals(3, leaderboard.get(2).rank());
    }

    @Test
    void excludesUsersWithoutRatings() {
        ratings.create(TestFixtures.rating(0, alice.id(), 1, 5, null, true));

        List<LeaderboardEntryResponse> leaderboard = service.leaderboard();

        assertEquals(1, leaderboard.size());
        assertEquals("alice", leaderboard.get(0).username());
        assertEquals(false, leaderboard.stream().anyMatch(entry -> entry.userId() == dave.id()));
        assertEquals(4, users.findAll().size());
    }

    @Test
    void isEmptyWhenNoRatingsExist() {
        assertTrue(service.leaderboard().isEmpty());
    }

    @Test
    void ratingCountOutranksHigherAverageScore() {
        ratings.create(TestFixtures.rating(0, alice.id(), 1, 2, null, true));
        ratings.create(TestFixtures.rating(0, alice.id(), 2, 2, null, true));
        ratings.create(TestFixtures.rating(0, alice.id(), 3, 2, null, true));
        ratings.create(TestFixtures.rating(0, bob.id(), 1, 5, null, true));

        List<LeaderboardEntryResponse> leaderboard = service.leaderboard();

        assertEquals("alice", leaderboard.get(0).username());
        assertEquals(3, leaderboard.get(0).ratingCount());
        assertEquals(2.0, leaderboard.get(0).averageScore());
        assertEquals("bob", leaderboard.get(1).username());
        assertEquals(1, leaderboard.get(1).ratingCount());
        assertEquals(5.0, leaderboard.get(1).averageScore());
    }

    @Test
    void breaksTiesByUsernameCaseInsensitively() {
        User zara = users.seed("Zara");
        User anna = users.seed("anna");
        ratings.create(TestFixtures.rating(0, zara.id(), 1, 5, null, true));
        ratings.create(TestFixtures.rating(0, anna.id(), 1, 5, null, true));

        List<LeaderboardEntryResponse> leaderboard = service.leaderboard();

        assertEquals(List.of("anna", "Zara"),
                leaderboard.stream().map(LeaderboardEntryResponse::username).toList());
        assertEquals(1, leaderboard.get(0).rank());
        assertEquals(2, leaderboard.get(1).rank());
    }

    @Test
    void roundsAverageScoreToTwoDecimals() {
        ratings.create(TestFixtures.rating(0, alice.id(), 1, 5, null, true));
        ratings.create(TestFixtures.rating(0, alice.id(), 2, 4, null, true));
        ratings.create(TestFixtures.rating(0, alice.id(), 3, 4, null, true));

        LeaderboardEntryResponse entry = service.leaderboard().get(0);

        assertEquals(alice.id(), entry.userId());
        assertEquals(3, entry.ratingCount());
        assertEquals(4.33, entry.averageScore());
    }

    @Test
    void ignoresRatingsFromUnknownUsers() {
        ratings.create(TestFixtures.rating(0, 999, 1, 5, null, true));
        ratings.create(TestFixtures.rating(0, alice.id(), 1, 3, null, true));

        List<LeaderboardEntryResponse> leaderboard = service.leaderboard();

        assertEquals(1, leaderboard.size());
        assertEquals("alice", leaderboard.get(0).username());
    }
}
