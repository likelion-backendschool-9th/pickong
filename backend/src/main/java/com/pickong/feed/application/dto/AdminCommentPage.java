package com.pickong.feed.application.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record AdminCommentPage(List<Item> items, boolean hasNext) {

    public record Item(long id, UUID feedId, String content, String authorUsername, String authorName, boolean reply,
            boolean hidden, long reportCount, OffsetDateTime createdAt) {
    }
}
