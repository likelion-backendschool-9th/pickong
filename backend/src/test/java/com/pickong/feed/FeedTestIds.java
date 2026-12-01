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

    /**
     * 게시물의 첫 장소 카드 id (#308). 없으면 장소 없는 카드를 만듦
     * 사진은 반드시 카드에 속해서(feed_photos.section_id NOT NULL), SQL로 사진을 넣는 테스트가 씀
     */
    public static long sectionOf(JdbcTemplate jdbc, long feedId) {
        jdbc.update("INSERT INTO feed_sections (feed_id, sort_order) VALUES (?, 0) ON CONFLICT (feed_id, sort_order) DO NOTHING", feedId);
        return jdbc.queryForObject("SELECT id FROM feed_sections WHERE feed_id = ? AND sort_order = 0", Long.class, feedId);
    }
}
