package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import com.pickong.feed.application.dto.FeedCursor;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 추천 탭의 취향 · 탐색 섞기 (#602)를 실제 DB로 확인함
 * 게시물 content는 취향 줄기 "T1~"(카페, 10 · 20분 전...), 탐색 줄기 "E1~"(공원, 15 · 25분 전...)이고 숫자가 작을수록 최근 글임
 * 다른 테스트가 남긴 게시물이 순서를 어지럽히지 않도록 시작할 때 게시물을 모두 지움 (테스트 트랜잭션이 끝나면 되돌아감)
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class RecommendedMixIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long author;
    private long cafe;
    private long park;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM feeds");
        me = insertUser();
        author = insertUser();
        cafe = insertPlace("CAFE", 126.923, 37.556); // 서울특별시 마포구
        park = insertPlace("PARK", 126.923, 37.556);
    }

    private void tasteFeeds(int count) {
        for (int i = 1; i <= count; i++) {
            insertFeed("T" + i, i * 10, cafe);
        }
    }

    private void exploreFeeds(int count) {
        for (int i = 1; i <= count; i++) {
            insertFeed("E" + i, i * 10 + 5, park);
        }
    }

    // ── 섞기 ───────────────────────────────────────────────

    @Test
    @DisplayName("취향을 고른 적 없으면 지금처럼 최신순이다")
    void withoutInterestsIsLatestFirst() throws Exception {
        tasteFeeds(3);
        exploreFeeds(3);

        List<String> contents = page(me, null, 50, null).contents;
        assertThat(contents).hasSize(6);
        assertThat(contents.indexOf("T3")).isGreaterThan(contents.indexOf("T1"));
        assertThat(contents.indexOf("E3")).isGreaterThan(contents.indexOf("E1"));
    }

    @Test
    @DisplayName("카페 취향이면 취향 탐색 취향 탐색 취향 순서로 섞고, 줄기 안에서는 최신순이다")
    void interleavesTasteAndExplore() throws Exception {
        interest(me, "CAFE_TOUR");
        tasteFeeds(5);
        exploreFeeds(5);

        assertThat(page(me, null, 5, null).contents).containsExactly("T1", "E1", "T2", "E2", "T3");
    }

    @Test
    @DisplayName("같은 카페 카테고리인 취향 두 개를 골라도 카테고리는 한 번만 쓰고, 다른 카테고리 글은 탐색 줄기다")
    void sameCategoryTwice() throws Exception {
        interest(me, "CAFE_TOUR");
        interest(me, "DESSERT_BAKERY");
        tasteFeeds(3);
        exploreFeeds(3);

        assertThat(page(me, null, 4, null).contents).containsExactly("T1", "E1", "T2", "E2");
    }

    @Test
    @DisplayName("취향 글이 모자라면 탐색 글로 한 페이지를 채운다")
    void fillsWithExplore() throws Exception {
        interest(me, "CAFE_TOUR");
        tasteFeeds(1);
        exploreFeeds(5);

        assertThat(page(me, null, 4, null).contents).containsExactly("T1", "E1", "E2", "E3");
    }

    @Test
    @DisplayName("취향과 맞는 글이 하나도 없으면 탐색 글만 최신순으로 나온다")
    void noMatchingFeeds() throws Exception {
        interest(me, "SHOP");
        exploreFeeds(3);

        Page first = page(me, null, 10, null);
        assertThat(first.contents).hasSize(3);
        assertThat(first.contents.indexOf("E3")).isGreaterThan(first.contents.indexOf("E1"));
    }

    @Test
    @DisplayName("장소가 여러 개인 글은 하나라도 취향에 맞으면 취향 줄기에만 한 번 나온다")
    void feedWithTwoPlaces() throws Exception {
        interest(me, "CAFE_TOUR");
        long both = insertFeed("BOTH", 0, cafe);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", both, park);
        exploreFeeds(2);

        List<String> contents = page(me, null, 10, null).contents;
        assertThat(contents).containsExactly("BOTH", "E1", "E2");
    }

    // ── 페이지 이어받기 ───────────────────────────────────

    @Test
    @DisplayName("cursor로 끝까지 넘기면 모든 글이 중복 없이 한 번씩 나오고, 각 줄기는 최신순을 지킨다")
    void paginatesWithoutDuplicatesOrGaps() throws Exception {
        interest(me, "CAFE_TOUR");
        tasteFeeds(7);
        exploreFeeds(9);

        List<String> all = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            Page page = page(me, cursor, 4, null);
            all.addAll(page.contents);
            cursor = page.nextCursor;
            assertThat(page.hasNext).isEqualTo(cursor != null);
            pages++;
        } while (cursor != null && pages < 20);

        assertThat(all).hasSize(16).doesNotHaveDuplicates();
        assertThat(all.stream().filter(c -> c.startsWith("T"))).containsExactly("T1", "T2", "T3", "T4", "T5", "T6", "T7");
        assertThat(all.stream().filter(c -> c.startsWith("E")))
                .containsExactly("E1", "E2", "E3", "E4", "E5", "E6", "E7", "E8", "E9");
    }

    @Test
    @DisplayName("취향 글이 먼저 끝나도 탐색 글이 이어지고, 마지막 페이지의 nextCursor는 null이다")
    void tasteEndsFirst() throws Exception {
        interest(me, "CAFE_TOUR");
        tasteFeeds(2);
        exploreFeeds(6);

        List<String> all = new ArrayList<>();
        String cursor = null;
        Page last = null;
        for (int i = 0; i < 10; i++) {
            last = page(me, cursor, 3, null);
            all.addAll(last.contents);
            cursor = last.nextCursor;
            if (cursor == null) {
                break;
            }
        }

        assertThat(all).hasSize(8).doesNotHaveDuplicates();
        assertThat(last.hasNext).isFalse();
        assertThat(last.nextCursor).isNull();
    }

    @Test
    @DisplayName("페이지 사이에 새 글이 올라와도 이미 받은 글은 다시 나오지 않는다")
    void newFeedBetweenPages() throws Exception {
        interest(me, "CAFE_TOUR");
        tasteFeeds(4);
        exploreFeeds(4);

        Page first = page(me, null, 4, null);
        insertFeed("NEW", -1, cafe); // 가장 최근 글
        Page second = page(me, first.nextCursor, 4, null);

        assertThat(second.contents).doesNotContainAnyElementsOf(first.contents).doesNotContain("NEW");
    }

    @Test
    @DisplayName("줄기가 하나이던 때 받은 cursor도 받는다: 두 줄기 모두 그 글보다 오래된 글부터 읽는다")
    void legacyCursorIsAccepted() throws Exception {
        interest(me, "CAFE_TOUR");
        tasteFeeds(3);
        exploreFeeds(3);
        long t2 = feedId("T2");
        String legacy = new FeedCursor(
                jdbc.queryForObject("SELECT created_at FROM feeds WHERE id = ?", OffsetDateTime.class, t2),
                jdbc.queryForObject("SELECT public_id FROM feeds WHERE id = ?", UUID.class, t2)).encode();

        // T2(20분 전)보다 오래된 글: T3(30분 전), E2(25분 전), E3(35분 전)
        assertThat(page(me, legacy, 10, null).contents).containsExactlyInAnyOrder("T3", "E2", "E3");
    }

    @Test
    @DisplayName("cursor 형식이 틀리면 400 INVALID_CURSOR")
    void invalidCursor() throws Exception {
        for (String bad : List.of("r.x.y", "r.a.b.c", "garbage")) {
            mvc.perform(as(me, get("/api/v1/feeds").param("tab", "recommended").param("limit", "5").param("cursor", bad)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
        }
    }

    // ── 다른 규칙과 함께 ──────────────────────────────────

    @Test
    @DisplayName("지역 필터와 함께 쓰면 두 줄기 모두 그 지역의 글만 나온다")
    void withRegionFilter() throws Exception {
        interest(me, "CAFE_TOUR");
        long suwonCafe = insertPlace("CAFE", 127.010, 37.301);
        insertFeed("SUWON-T", 0, suwonCafe);
        tasteFeeds(2);
        exploreFeeds(2);

        assertThat(page(me, null, 10, "서울특별시 마포구").contents).containsExactly("T1", "E1", "T2", "E2")
                .doesNotContain("SUWON-T");
    }

    @Test
    @DisplayName("내 글, 팔로워 공개 글, 차단한 사람의 글은 두 줄기 모두에서 빠진다")
    void keepsExistingExclusions() throws Exception {
        interest(me, "CAFE_TOUR");
        insertFeed("MINE", 0, cafe, me, "PUBLIC");
        insertFeed("FOLLOWERS-ONLY", 0, cafe, author, "FOLLOWERS");
        long blocked = insertUser();
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", me, blocked);
        insertFeed("BLOCKED-T", 0, cafe, blocked, "PUBLIC");
        insertFeed("BLOCKED-E", 0, park, blocked, "PUBLIC");
        tasteFeeds(1);
        exploreFeeds(1);

        assertThat(page(me, null, 10, null).contents).containsExactly("T1", "E1");
    }

    // ── 도구 ──────────────────────────────────────────────

    private record Page(List<String> contents, String nextCursor, boolean hasNext) {
    }

    private Page page(long userId, String cursor, int limit, String region) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/feeds").param("tab", "recommended").param("limit", String.valueOf(limit));
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        if (region != null) {
            request.param("region", region);
        }
        String body = mvc.perform(as(userId, request)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        return new Page(JsonPath.read(body, "$.feeds[*].content"), JsonPath.read(body, "$.nextCursor"), JsonPath.read(body, "$.hasNext"));
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }

    private void interest(long userId, String code) {
        jdbc.update("INSERT INTO user_interests (user_id, code, created_at) VALUES (?, ?, now())", userId, code);
    }

    private long feedId(String content) {
        return jdbc.queryForObject("SELECT id FROM feeds WHERE content = ?", Long.class, content);
    }

    private long insertFeed(String content, int minutesAgo, long placeId) {
        return insertFeed(content, minutesAgo, placeId, author, "PUBLIC");
    }

    private long insertFeed(String content, int minutesAgo, long placeId, long userId, String visibility) {
        long id = jdbc.queryForObject("""
                INSERT INTO feeds (user_id, content, visibility, created_at)
                VALUES (?, ?, ?, now() - make_interval(mins => ?)) RETURNING id
                """, Long.class, userId, content, visibility, minutesAgo);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", id, placeId);
        return id;
    }

    private long insertPlace(String category, double lng, double lat) {
        return jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility)
                VALUES ('SYSTEM', '추천 확인용', ST_SetSRID(ST_MakePoint(?, ?), 4326)::geography, ?, 'PUBLIC')
                RETURNING id
                """, Long.class, lng, lat, category);
    }

    private long insertUser() {
        String username = "m" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둠
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }
}
