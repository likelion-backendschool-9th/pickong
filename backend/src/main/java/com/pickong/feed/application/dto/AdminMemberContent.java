package com.pickong.feed.application.dto;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** 관리자 회원 상세의 게시물·댓글. 삭제한 글은 없고, 숨긴 글은 hidden으로 남깁니다. */
public record AdminMemberContent(long postCount, long commentCount, List<Post> posts, List<Comment> comments) {

    public AdminMemberContent {
        posts = List.copyOf(posts);
        comments = List.copyOf(comments);
    }

    public record Post(UUID id, String title, String imageUrl, OffsetDateTime createdAt, boolean hidden, long reportCount) {
    }

    public record Comment(long id, UUID postId, String content, OffsetDateTime createdAt, boolean hidden) {
    }
}
