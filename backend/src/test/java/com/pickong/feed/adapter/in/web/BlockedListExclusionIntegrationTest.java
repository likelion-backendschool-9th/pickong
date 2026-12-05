package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.feed.FeedTestIds;
import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.AdminPrincipal;
import com.pickong.common.security.LoginUser;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * 차단 사이인 회원을 목록에서 빼는지 실제 DB로 확인함 (#179 2단계)
 * 추천 탭 · 추천 지도(user_blocks NOT EXISTS SQL) · 프로필 게시물 · 팔로잉 탭 · 댓글 목록 · 답글 목록
 * me가 blocked를 차단함. 효과는 양방향이라 blocked 쪽에서 봐도 똑같이 빠져야 됨. third는 둘 다와 상관없는 회원
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class BlockedListExclusionIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long blocked;
    private long third;
    private long place;

    @BeforeEach
    void setUp() {
        me = insertUser();
        blocked = insertUser();
        third = insertUser();
        place = jdbc.queryForObject("""
                INSERT INTO places (source_type, name, location, category, visibility, region)
                VALUES ('SYSTEM', '차단 확인용', ST_SetSRID(ST_MakePoint(127.0, 37.5), 4326)::geography, 'CAFE', 'PUBLIC', '서울')
                RETURNING id
                """, Long.class);
    }

    @Test
    @DisplayName("추천 탭: 차단 사이인 회원의 글은 양방향으로 빠지고, 상관없는 회원 글은 그대로")
    void recommendedTab() throws Exception {
        long mine = insertFeed(me);
        long theirs = insertFeed(blocked);
        long thirds = insertFeed(third);
        block(me, blocked);

        assertThat(recommendedIds(me)).contains(thirds).doesNotContain(theirs);
        assertThat(recommendedIds(blocked)).contains(thirds).doesNotContain(mine);
        // 상관없는 회원에게는 둘 다 보임
        assertThat(recommendedIds(third)).contains(mine, theirs);
    }

    @Test
    @DisplayName("추천 탭 페이지: 빠진 글을 건너뛰고 커서가 그대로 이어짐 (limit 1로 두 페이지)")
    void recommendedPaging() throws Exception {
        long older = insertFeed(third);
        insertFeed(blocked);
        long newer = insertFeed(third);
        block(me, blocked);

        String first = body(as(me, get("/api/v1/feeds").param("tab", "recommended").param("limit", "1")));
        String cursor = JsonPath.read(first, "$.nextCursor");
        String second = body(as(me, get("/api/v1/feeds").param("tab", "recommended").param("limit", "1")
                .param("cursor", cursor)));

        assertThat(JsonPath.<String>read(first, "$.feeds[0].id")).isEqualTo(FeedTestIds.publicId(jdbc, newer));
        assertThat(JsonPath.<String>read(second, "$.feeds[0].id")).isEqualTo(FeedTestIds.publicId(jdbc, older));
    }

    @Test
    @DisplayName("추천 지도: 차단 사이인 회원의 글은 장소 핀의 게시물에서 양방향으로 빠짐")
    void recommendedMap() throws Exception {
        long mine = insertFeed(me);
        long theirs = insertFeed(blocked);
        long thirds = insertFeed(third);
        block(me, blocked);

        assertThat(placeFeedIds(me)).contains(thirds).doesNotContain(theirs);
        assertThat(placeFeedIds(blocked)).contains(thirds).doesNotContain(mine);
        assertThat(placeFeedIds(third)).contains(mine, theirs);
    }

    @Test
    @DisplayName("프로필 게시물: 차단 사이면 양방향으로 빈 목록 (오류 없이), 상관없는 회원에게는 그대로")
    void profileFeeds() throws Exception {
        insertFeed(me);
        insertFeed(blocked);
        block(me, blocked);

        assertThat(profileIds(me, usernameOf(blocked))).isEmpty();
        assertThat(profileIds(blocked, usernameOf(me))).isEmpty();
        assertThat(profileIds(third, usernameOf(blocked))).hasSize(1);
    }

    @Test
    @DisplayName("팔로잉 탭: 팔로우하던 사람을 차단하면 팔로우가 끊겨 그 사람 글이 빠짐")
    void followingTab() throws Exception {
        long theirs = insertFeed(blocked);
        mvc.perform(as(me, post("/api/v1/users/" + usernameOf(blocked) + "/follow"))).andExpect(status().isCreated());
        assertThat(followingIds(me)).contains(theirs);

        block(me, blocked);

        assertThat(followingIds(me)).doesNotContain(theirs);
    }

    @Test
    @DisplayName("팔로잉 탭 · 팔로잉 지도: 팔로우와 차단이 함께 남아 있어도(동시 요청 등) 차단 상대 글은 빠짐 (#237 리뷰)")
    void followingExcludesBlockedEvenIfFollowRemains() throws Exception {
        long theirs = insertFeed(blocked);
        long thirds = insertFeed(third);
        // 차단 API를 거치지 않고 두 행을 직접 넣어 "팔로우가 끊기지 않은" 상태를 만듦
        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?), (?, ?)", me, blocked, me, third);
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", blocked, me);

        assertThat(followingIds(me)).contains(thirds).doesNotContain(theirs);
        String body = body(as(me, get("/api/v1/feeds/places").param("tab", "following")));
        String placePublicId = jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, place);
        List<List<String>> groups = JsonPath.read(body, "$[?(@.place.id == '" + placePublicId + "')].postIds");
        List<Long> mapIds = groups.stream().flatMap(List::stream).map(id -> FeedTestIds.internalId(jdbc, id)).toList();
        assertThat(mapIds).contains(thirds).doesNotContain(theirs);
    }

    @Test
    @DisplayName("관리자는 차단 관계와 상관없이 댓글 · 답글을 모두 봄 (#237 리뷰)")
    void adminSeesAllComments() throws Exception {
        long feed = insertFeed(third);
        String blockedTop = comment(blocked, feed, "차단 상대 댓글", null);
        comment(me, feed, "내가 단 답글", blockedTop);
        String myTop = comment(me, feed, "내 댓글", null);
        comment(blocked, feed, "차단 상대가 단 답글", myTop);
        block(me, blocked);

        String all = body(asAdmin(get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(all, "$.comments[*].id")).containsExactly(blockedTop, myTop);
        assertThat(JsonPath.<List<Integer>>read(all, "$.comments[*].replyCount")).containsExactly(1, 1);
        String replies = body(asAdmin(get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments/" + blockedTop + "/replies").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(replies, "$.comments[*].content")).containsExactly("내가 단 답글");
    }

    @Test
    @DisplayName("댓글: 제3자 글에서 차단 사이인 회원의 댓글은 답글까지 통째로, 답글은 답글 수에서도 빠짐 (양방향)")
    void commentsOnThirdPartyFeed() throws Exception {
        long feed = insertFeed(third);
        String blockedTop = comment(blocked, feed, "차단 상대 댓글", null);
        comment(third, feed, "차단 상대 댓글에 단 답글", blockedTop);
        String thirdTop = comment(third, feed, "제3자 댓글", null);
        comment(blocked, feed, "차단 상대가 단 답글", thirdTop);
        comment(me, feed, "내가 단 답글", thirdTop);
        String myTop = comment(me, feed, "내 댓글", null);
        block(me, blocked);

        String mine = body(as(me, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(mine, "$.comments[*].id")).containsExactly(thirdTop, myTop);
        assertThat(JsonPath.<Integer>read(mine, "$.comments[0].replyCount")).isEqualTo(1);

        String replies = body(as(me, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments/" + thirdTop + "/replies").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(replies, "$.comments[*].content")).containsExactly("내가 단 답글");
        // 차단 상대의 댓글 아래 답글 목록은 없는 댓글처럼 404
        mvc.perform(as(me, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments/" + blockedTop + "/replies").param("limit", "10")))
                .andExpect(status().isNotFound());

        // 차단당한 쪽에서도 내 댓글 · 답글이 안 보임
        String theirs = body(as(blocked, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(theirs, "$.comments[*].id")).containsExactly(blockedTop, thirdTop);
        String theirReplies = body(as(blocked, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments/" + thirdTop + "/replies").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(theirReplies, "$.comments[*].content")).containsExactly("차단 상대가 단 답글");
    }

    @Test
    @DisplayName("댓글: 남은 답글이 차단 상대 것뿐인 삭제된 댓글은 자리 표시도 안 남음")
    void deletedPlaceholderWithOnlyBlockedReplies() throws Exception {
        long feed = insertFeed(third);
        String top = comment(third, feed, "곧 지울 댓글", null);
        comment(blocked, feed, "차단 상대 답글", top);
        mvc.perform(as(third, delete("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments/" + top))).andExpect(status().isNoContent());
        block(me, blocked);

        String mine = body(as(me, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(mine, "$.comments[*].id")).isEmpty();
        // 상관없는 회원에게는 "삭제된 댓글" 자리가 그대로
        String thirds = body(as(third, get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments").param("limit", "10")));
        assertThat(JsonPath.<List<String>>read(thirds, "$.comments[*].id")).containsExactly(top);
    }

    private void block(long blockerId, long targetId) throws Exception {
        mvc.perform(as(blockerId, post("/api/v1/users/" + usernameOf(targetId) + "/block"))).andExpect(status().isCreated());
    }

    private String comment(long userId, long feedId, String content, String parentId) throws Exception {
        String json = "{\"content\":\"" + content + "\",\"parentId\":" + (parentId == null ? "null" : "\"" + parentId + "\"") + "}";
        String body = mvc.perform(as(userId, post("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feedId) + "/comments")
                        .contentType(MediaType.APPLICATION_JSON).content(json)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private List<Long> recommendedIds(long viewer) throws Exception {
        return ids(body(as(viewer, get("/api/v1/feeds").param("tab", "recommended").param("limit", "50"))));
    }

    private List<Long> followingIds(long viewer) throws Exception {
        return ids(body(as(viewer, get("/api/v1/feeds").param("tab", "following").param("limit", "50"))));
    }

    private List<Long> profileIds(long viewer, String username) throws Exception {
        return ids(body(as(viewer, get("/api/v1/users/" + username + "/feeds").param("limit", "50"))));
    }

    private List<Long> ids(String page) {
        return JsonPath.<List<String>>read(page, "$.feeds[*].id").stream().map(id -> FeedTestIds.internalId(jdbc, id)).toList();
    }

    // 이 테스트가 만든 장소에 묶인 게시물 id만 (다른 테스트 데이터와 섞이지 않게)
    private List<Long> placeFeedIds(long viewer) throws Exception {
        String body = body(as(viewer, get("/api/v1/feeds/places").param("tab", "recommended")));
        String placePublicId = jdbc.queryForObject("SELECT CAST(public_id AS TEXT) FROM places WHERE id = ?", String.class, place);
        List<List<String>> groups = JsonPath.read(body, "$[?(@.place.id == '" + placePublicId + "')].postIds");
        return groups.stream().flatMap(List::stream).map(id -> FeedTestIds.internalId(jdbc, id)).toList();
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private long insertFeed(long userId) {
        long feedId = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, userId);
        jdbc.update("INSERT INTO feed_places (feed_id, place_id) VALUES (?, ?)", feedId, place);
        return feedId;
    }

    private long insertUser() {
        String username = "x" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        long id = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, username, username + "@example.com");
        // 필수 약관 재동의 필터에 걸리지 않도록 동의해 둠
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, id);
        return id;
    }

    private String usernameOf(long userId) {
        return jdbc.queryForObject("SELECT username FROM users WHERE id = ?", String.class, userId);
    }

    private MockHttpServletRequestBuilder asAdmin(MockHttpServletRequestBuilder request) {
        long adminId = jdbc.queryForObject("""
                INSERT INTO admins(username, password_hash, role, status)
                VALUES (?, 'test-only', 'OPERATOR', 'ACTIVE') RETURNING id
                """, Long.class, "a" + UUID.randomUUID().toString().substring(0, 8));
        return request.servletPath("/api/v1").with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new AdminPrincipal(adminId), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))));
    }

    private static MockHttpServletRequestBuilder as(long userId, MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(csrf()).with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }
}
