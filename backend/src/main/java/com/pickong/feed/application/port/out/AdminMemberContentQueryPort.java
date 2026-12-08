package com.pickong.feed.application.port.out;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** 회원 상세용 게시물·댓글 조회. reports 집계는 읽기 전용입니다. */
public interface AdminMemberContentQueryPort {

    long countPosts(long userId);

    long countComments(long userId);

    List<PostRow> findPosts(long userId, int limit);

    List<CommentRow> findComments(long userId, int limit);

    record PostRow(UUID id, String title, String storageKey, OffsetDateTime createdAt, boolean hidden, long reportCount) {
    }

    record CommentRow(long id, UUID postId, String content, OffsetDateTime createdAt, boolean hidden) {
    }
}
