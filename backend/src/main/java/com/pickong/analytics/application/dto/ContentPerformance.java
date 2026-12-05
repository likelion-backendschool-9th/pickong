package com.pickong.analytics.application.dto;

import java.util.List;
import java.util.UUID;

public record ContentPerformance(List<TopFeed> feeds, List<TopPlace> places, List<Count> regions, List<Count> authors) {

    public record TopFeed(UUID id, String title, String authorUsername, long likes, long bookmarks, long comments) {
    }

    public record TopPlace(String name, String region, long saves) {
    }

    public record Count(String name, long count) {
    }
}
