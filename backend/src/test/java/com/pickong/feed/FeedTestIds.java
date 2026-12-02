package com.pickong.feed;

import org.springframework.jdbc.core.JdbcTemplate;

/**
 * 테스트용: 게시물 내부 id ↔ 공개 id (#200)
 * 테스트는 SQL로 글을 넣어 내부 id를 받지만, API 경로 · 응답은 공개 id(UUID)만 씀
 */
public final class FeedTestIds {

    private FeedTestIds() {
    }

    /** 내부 id → API 경로에 넣을 공개 id */
    public static String publicId(JdbcTemplate jdbc, long feedId) {
        return jdbc.queryForObject("SELECT public_id::text FROM feeds WHERE id = ?", String.class, feedId);
    }

    /** API 응답의 공개 id → DB를 확인할 내부 id */
    public static long internalId(JdbcTemplate jdbc, String publicId) {
        return jdbc.queryForObject("SELECT id FROM feeds WHERE public_id = CAST(? AS uuid)", Long.class, publicId);
    }
}
