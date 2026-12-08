package at.technikum.mrp.http.controller;

import at.technikum.mrp.http.HttpResponse;
import at.technikum.mrp.http.RequestContext;
import at.technikum.mrp.service.LeaderboardService;

public final class LeaderboardController {
    private final LeaderboardService leaderboardService;

    public LeaderboardController(LeaderboardService leaderboardService) {
        this.leaderboardService = leaderboardService;
    }

    public HttpResponse leaderboard(RequestContext context) {
        return HttpResponse.ok(leaderboardService.leaderboard());
    }
}
