package com.pickong.feed.application.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.pickong.TestcontainersConfiguration;
import com.pickong.feed.application.port.in.FeedSearchUseCase;
import com.pickong.feed.domain.model.Feed;
import java.util.List;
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
 * 게시물 검색 SQL (#369, #370). 텍스트 항목 · 사진 한마디 · 장소(place) · 팔로우 · 차단(social) · 작성자(user) 테이블을
 * 함께 읽으므로 실제 쿼리로 확인합니다. 다른 테스트 데이터와 섞이지 않도록 본문에 테스트마다 다른 낱말을 씁니다.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedSearchIntegrationTest {

    @Autowired
    FeedSearchUseCase search;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long other;

    @BeforeEach
    void setUp() {
        me = user();
        other = user();
    }

    @Test
    @DisplayName("본문 · 텍스트 항목 · 사진 한마디 · 게시물 장소 이름에서 찾음")
    void searchesEveryText() {
        feed(other, "누리찾기 본문", "PUBLIC");
        note(feed(other, "텍스트 항목 글", "PUBLIC"), "누리찾기 텍스트");
        photo(feed(other, "사진 한마디 글", "PUBLIC"), "누리찾기 한마디");
        feedPlace(feed(other, "장소 글", "PUBLIC"), place("누리찾기카페", false));
        feed(other, "관계없는 글", "PUBLIC");

        assertThat(contents("누리찾기")).containsExactlyInAnyOrder("누리찾기 본문", "텍스트 항목 글", "사진 한마디 글", "장소 글");
    }

    @Test
    @DisplayName("대소문자는 무시하고, 장소 이름은 띄어쓰기도 무시함")
    void ignoresCaseAndPlaceSpacing() {
        feed(other, "Nuri Coffee 후기", "PUBLIC");
        feedPlace(feed(other, "맥도날드 다녀옴", "PUBLIC"), place("한국누리맥도날드강남2호점", false));

        assertThat(contents("nuri coffee")).containsExactly("Nuri Coffee 후기");
        assertThat(contents("누리맥도날드 강남")).containsExactly("맥도날드 다녀옴");
    }

    @Test
    @DisplayName("본문은 띄어쓰기를 그대로 비교하고, 작성자 이름 · 삭제된 장소 이름으로는 찾지 않음")
    void textSpacingAuthorAndDeletedPlace() {
        String username = jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, other);
        feed(other, "누리 띄어 쓴 본문", "PUBLIC");
        feedPlace(feed(other, "삭제된 장소 글", "PUBLIC"), place("누리삭제장소", true));

        assertThat(contents("누리띄어")).isEmpty();
        assertThat(contents(username)).isEmpty();
        assertThat(contents("누리삭제장소")).isEmpty();
    }

    @Test
    @DisplayName("검색어의 % · _ · \\는 글자 그대로 찾음")
    void likeWildcardsAreLiteral() {
        feed(other, "누리할인 50% 쿠폰", "PUBLIC");
        feed(other, "누리할인 500원 쿠폰", "PUBLIC");
        feed(other, "누리메뉴 a_b", "PUBLIC");
        feed(other, "누리메뉴 axb", "PUBLIC");
        feed(other, "누리경로 c\\d", "PUBLIC");
        feed(other, "누리경로 cd", "PUBLIC");

        assertThat(contents("누리할인 50%")).containsExactly("누리할인 50% 쿠폰");
        assertThat(contents("누리메뉴 a_b")).containsExactly("누리메뉴 a_b");
        assertThat(contents("누리경로 c\\d")).containsExactly("누리경로 c\\d");
    }

    @Test
    @DisplayName("공개 범위: 내 글 전부, 남의 전체 공개, 팔로우한 사람의 팔로워 공개만")
    void visibilityByRelation() {
        long followed = user();
        follow(me, followed);
        for (String visibility : List.of("PUBLIC", "FOLLOWERS", "PRIVATE")) {
            feed(me, "누리범위 나 " + visibility, visibility);
            feed(followed, "누리범위 팔로우한사람 " + visibility, visibility);
            feed(other, "누리범위 모르는사람 " + visibility, visibility);
        }

        assertThat(contents("누리범위")).containsExactlyInAnyOrder(
                "누리범위 나 PUBLIC", "누리범위 나 FOLLOWERS", "누리범위 나 PRIVATE",
                "누리범위 팔로우한사람 PUBLIC", "누리범위 팔로우한사람 FOLLOWERS",
                "누리범위 모르는사람 PUBLIC");
    }

    @Test
    @DisplayName("차단 사이(양방향) · 활동 중이 아닌 작성자 · 삭제 · 관리자 숨김은 뺌 (남끼리의 차단은 상관없음)")
    void excludesBlockedInactiveDeletedHidden() {
        long blockedByMe = user();
        long blockingMe = user();
        long followedThenBlocked = user();
        follow(me, followedThenBlocked);
        block(me, blockedByMe);
        block(blockingMe, me);
        block(me, followedThenBlocked);
        block(other, user());
        feed(other, "누리제외 정상", "PUBLIC");
        feed(blockedByMe, "누리제외 내가차단", "PUBLIC");
        feed(blockingMe, "누리제외 나를차단", "PUBLIC");
        feed(followedThenBlocked, "누리제외 팔로우했지만차단", "FOLLOWERS");
        jdbc.update("UPDATE feeds SET deleted_at = now() WHERE id = ?", feed(other, "누리제외 삭제", "PUBLIC"));
        jdbc.update("UPDATE feeds SET hidden_at = now() WHERE id = ?", feed(other, "누리제외 숨김", "PUBLIC"));
        for (String status : List.of("SUSPENDED", "BANNED", "WITHDRAWN_PENDING", "WITHDRAWN")) {
            long author = user();
            feed(author, "누리제외 " + status, "PUBLIC");
            jdbc.update("UPDATE users SET status = ? WHERE id = ?", status, author);
        }

        assertThat(contents("누리제외")).containsExactly("누리제외 정상");
    }

    @Test
    @DisplayName("최신순(작성 시각, 같으면 공개 id 내림차순)이고 최대 50개")
    void newestFirstAndLimit() {
        long older = feed(other, "누리순서 예전", "PUBLIC");
        long newer = feed(other, "누리순서 최근", "PUBLIC");
        long sameA = feed(other, "누리순서 같은시각A", "PUBLIC");
        long sameB = feed(other, "누리순서 같은시각B", "PUBLIC");
        jdbc.update("UPDATE feeds SET created_at = '2026-01-01T00:00:00Z' WHERE id = ?", older);
        jdbc.update("UPDATE feeds SET created_at = '2026-03-01T00:00:00Z' WHERE id = ?", newer);
        jdbc.update("UPDATE feeds SET created_at = '2026-02-01T00:00:00Z' WHERE id IN (?, ?)", sameA, sameB);
        List<Long> sameByPublicIdDesc = jdbc.queryForList(
                "SELECT id FROM feeds WHERE id IN (?, ?) ORDER BY public_id DESC", Long.class, sameA, sameB);
        for (int i = 0; i < 55; i++) {
            feed(other, "누리개수 " + i, "PUBLIC");
        }

        assertThat(search.search(me, "누리순서")).extracting(Feed::getId)
                .containsExactly(newer, sameByPublicIdDesc.get(0), sameByPublicIdDesc.get(1), older);
        assertThat(search.search(me, "누리개수")).hasSize(FeedSearchUseCase.MAX_RESULTS);
    }

    private List<String> contents(String query) {
        return search.search(me, query).stream().map(Feed::getContent).toList();
    }

    private long user() {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    private long feed(long userId, String content, String visibility) {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, ?, ?) RETURNING id",
                Long.class, userId, content, visibility);
    }

    private void note(long feedId, String content) {
        jdbc.update("INSERT INTO feed_notes (feed_id, sort_order, content) VALUES (?, 1, ?)", feedId, content);
        jdbc.update("UPDATE feeds SET split_content = true WHERE id = ?", feedId);
    }

    private void photo(long feedId, String caption) {
        long owner = jdbc.queryForObject("SELECT user_id FROM feeds WHERE id = ?", Long.class, feedId);
        long media = jdbc.queryForObject("""
                INSERT INTO media_files (user_id, status, storage_key, url) VALUES (?, 'UPLOADED', ?, ?) RETURNING id
                """, Long.class, owner, "feeds/" + UUID.randomUUID() + ".jpg", "https://cdn.example/" + UUID.randomUUID() + ".jpg");
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order, caption) VALUES (?, ?, 0, ?)",
                feedId, media, caption);
        jdbc.update("UPDATE feeds SET split_content = true WHERE id = ?", feedId);
    }

    private long place(String name, boolean deleted) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, region, deleted_at)
                VALUES ('SYSTEM', ?, ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC', '서울',
                        CASE WHEN ? THEN now() END)
                RETURNING id
                """, Long.class, name, deleted);
    }

    private void feedPlace(long feedId, long placeId) {
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feedId, placeId);
    }

    private void follow(long follower, long followee) {
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", follower, followee);
    }

    private void block(long blocker, long blocked) {
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", blocker, blocked);
    }
}
