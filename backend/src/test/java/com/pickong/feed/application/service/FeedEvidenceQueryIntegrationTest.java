package com.pickong.feed.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.feed.application.dto.FeedEvidence;
import com.pickong.feed.application.dto.FeedEvidence.Item;
import com.pickong.feed.application.dto.FeedEvidence.Kind;
import com.pickong.feed.application.port.in.FeedEvidenceQueryUseCase;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/**
 * 신고용 게시물 모습 (#362)을 실제 DB(feeds, feed_photos, feed_notes)로 확인합니다.
 * 다른 모듈이 in-port로 받아 가는 값이 게시물 화면과 같은 순서인지 봅니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedEvidenceQueryIntegrationTest {

    @Autowired
    FeedEvidenceQueryUseCase evidence;

    @Autowired
    JdbcTemplate jdbc;

    private long me;

    @BeforeEach
    void setUp() {
        String username = "e" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    @Test
    @DisplayName("본문 없이 쓴 사진, 텍스트 글(#308)을 sort_order대로 읽고, 사진 id와 한마디가 같이 나옴")
    void readsItemsFromDb() {
        long feed = jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, visibility, split_content) VALUES (?, NULL, 'PUBLIC', true) RETURNING id",
                Long.class, me);
        long first = media();
        long third = media();
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order, caption) VALUES (?, ?, 0, '첫 사진 한마디')", feed, first);
        jdbc.update("INSERT INTO feed_notes (feed_id, sort_order, content) VALUES (?, 1, '텍스트 항목')", feed);
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order) VALUES (?, ?, 2)", feed, third);

        FeedEvidence result = evidence.evidenceOf(feed).orElseThrow();

        assertThat(result.content()).isNull();
        assertThat(result.items()).containsExactly(
                new Item(Kind.PHOTO, 1, "첫 사진 한마디", first),
                new Item(Kind.NOTE, 2, "텍스트 항목", null),
                new Item(Kind.PHOTO, 3, null, third));
        assertThat(result.mediaFileIds()).containsExactly(first, third);
        assertThat(result.fullText()).isEqualTo("[사진 1] 첫 사진 한마디\n[텍스트 2] 텍스트 항목\n[사진 3]");
    }

    @Test
    @DisplayName("없는 게시물, 소프트 삭제된 게시물은 빈 값")
    void missingOrDeleted() {
        long deleted = jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, visibility, deleted_at) VALUES (?, '지운 글', 'PUBLIC', now()) RETURNING id",
                Long.class, me);

        assertThat(evidence.evidenceOf(9_999_999L)).isEmpty();
        assertThat(evidence.evidenceOf(deleted)).isEmpty();
    }

    @Test
    @DisplayName("여러 게시물을 한 번에 읽어도 게시물마다 항목이 섞이지 않고, 없음 · 삭제는 빠짐")
    void readsManyAtOnce() {
        long withNote = jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, visibility, split_content) VALUES (?, '첫 글', 'PUBLIC', true) RETURNING id",
                Long.class, me);
        jdbc.update("INSERT INTO feed_notes (feed_id, sort_order, content) VALUES (?, 0, '첫 글 텍스트')", withNote);
        long withPhoto = jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, visibility, split_content) VALUES (?, NULL, 'PUBLIC', true) RETURNING id",
                Long.class, me);
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order, caption) VALUES (?, ?, 0, '둘째 글 한마디')",
                withPhoto, media());
        long deleted = jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, visibility, deleted_at) VALUES (?, '지운 글', 'PUBLIC', now()) RETURNING id",
                Long.class, me);

        var found = evidence.evidenceOf(java.util.List.of(withNote, withPhoto, deleted, 9_999_999L));

        assertThat(found).containsOnlyKeys(withNote, withPhoto);
        assertThat(found.get(withNote).fullText()).isEqualTo("첫 글\n\n[텍스트 1] 첫 글 텍스트");
        assertThat(found.get(withPhoto).fullText()).isEqualTo("[사진 1] 둘째 글 한마디");
    }

    private long media() {
        return jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, purpose) VALUES (?, 'UPLOADED', ?, 'FEED') RETURNING id
                """, Long.class, me, "feeds/" + UUID.randomUUID() + ".webp");
    }
}
