package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** GET /me/bookmarked-feeds (#420): 순서, 페이지, 지금 볼 수 없는 글 제외를 실제 DB로 확인 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class BookmarkedFeedIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private long author;
    private int minutesAgo;

    @BeforeEach
    void setUp() {
        me = user();
        author = user();
        minutesAgo = 100;
    }

    @Test
    @DisplayName("북마크한 시각 최신순이고, 페이지를 넘겨도 이어진다")
    void ordersByBookmarkTimeAcrossPages() throws Exception {
        long first = feed(author, "먼저 쓴 글", "PUBLIC");
        long second = feed(author, "나중에 쓴 글", "PUBLIC");
        bookmark(second);
        bookmark(first); // 먼저 쓴 글을 나중에 북마크

        String page1 = body(list().param("limit", "1"));
        assertThat(contents(page1)).containsExactly("먼저 쓴 글");
        String cursor = JsonPath.read(page1, "$.nextCursor");

        String page2 = body(list().param("limit", "1").param("cursor", cursor));
        assertThat(contents(page2)).containsExactly("나중에 쓴 글");
        assertThat((String) JsonPath.read(page2, "$.nextCursor")).isNull();
    }

    @Test
    @DisplayName("지금 볼 수 없는 글은 빠지고 북마크는 남으며, 내 글은 나만 보기여도 나온다")
    void excludesUnreadable() throws Exception {
        bookmark(feed(author, "공개", "PUBLIC"));
        bookmark(feed(author, "팔로워 공개", "FOLLOWERS"));
        bookmark(feed(author, "나만 보기", "PRIVATE"));
        long hidden = feed(author, "숨김", "PUBLIC");
        bookmark(hidden);
        jdbc.update("UPDATE feeds SET hidden_at = now() WHERE id = ?", hidden);
        long deleted = feed(author, "삭제", "PUBLIC");
        bookmark(deleted);
        jdbc.update("UPDATE feeds SET deleted_at = now() WHERE id = ?", deleted);
        bookmark(feed(me, "내 나만 보기", "PRIVATE"));

        assertThat(contents(body(list().param("limit", "50")))).containsExactly("내 나만 보기", "공개");

        jdbc.update("INSERT INTO follows (follower_id, followee_id) VALUES (?, ?)", me, author);
        assertThat(contents(body(list().param("limit", "50")))).containsExactly("내 나만 보기", "팔로워 공개", "공개");

        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", author, me);
        assertThat(contents(body(list().param("limit", "50")))).containsExactly("내 나만 보기");

        jdbc.update("DELETE FROM user_blocks WHERE blocker_id = ?", author);

        // 반대 방향: 내가 작성자를 차단해도 빠짐
        jdbc.update("INSERT INTO user_blocks (blocker_id, blocked_id) VALUES (?, ?)", me, author);
        assertThat(contents(body(list().param("limit", "50")))).containsExactly("내 나만 보기");
        jdbc.update("DELETE FROM user_blocks WHERE blocker_id = ?", me);
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", author);
        assertThat(contents(body(list().param("limit", "50")))).containsExactly("내 나만 보기");

        assertThat(jdbc.queryForObject("SELECT count(*) FROM feed_bookmarks WHERE user_id = ?", Integer.class, me))
                .isEqualTo(6);
    }

    @Test
    @DisplayName("작성자가 정지, 영구 정지, 탈퇴 유예, 탈퇴면 빠지고, 다시 활동 중이 되면 나온다")
    void excludesInactiveAuthors() throws Exception {
        bookmark(feed(author, "작성자 상태", "PUBLIC"));

        for (String inactive : List.of("SUSPENDED", "BANNED", "WITHDRAWN_PENDING", "WITHDRAWN")) {
            jdbc.update("UPDATE users SET status = ? WHERE id = ?", inactive, author);
            assertThat(contents(body(list().param("limit", "50")))).as(inactive).isEmpty();
        }

        jdbc.update("UPDATE users SET status = 'ACTIVE' WHERE id = ?", author);
        assertThat(contents(body(list().param("limit", "50")))).containsExactly("작성자 상태");
    }

    @Test
    @DisplayName("관리자가 숨긴 글은 내 글이어도 빠지고, 숨김을 해제하면 다시 나온다")
    void hiddenFeeds() throws Exception {
        long others = feed(author, "남의 숨김 글", "PUBLIC");
        long mine = feed(me, "내 숨김 글", "PUBLIC");
        bookmark(others);
        bookmark(mine);
        jdbc.update("UPDATE feeds SET hidden_at = now() WHERE id IN (?, ?)", others, mine);

        assertThat(contents(body(list().param("limit", "50")))).isEmpty();

        jdbc.update("UPDATE feeds SET hidden_at = NULL WHERE id IN (?, ?)", others, mine);
        assertThat(contents(body(list().param("limit", "50")))).containsExactly("내 숨김 글", "남의 숨김 글");
    }

    @Test
    @DisplayName("볼 수 없는 북마크가 섞여 있어도 한 페이지는 limit만큼 채운다")
    void keepsPageSizeWhenSomeAreHidden() throws Exception {
        long stranger = user();
        jdbc.update("UPDATE users SET status = 'SUSPENDED' WHERE id = ?", stranger);
        bookmark(feed(author, "첫째", "PUBLIC"));
        bookmark(feed(stranger, "정지 회원 글", "PUBLIC"));
        bookmark(feed(author, "둘째", "PUBLIC"));

        String page = body(list().param("limit", "2"));
        assertThat(contents(page)).containsExactly("둘째", "첫째");
        assertThat((String) JsonPath.read(page, "$.nextCursor")).isNull();
    }

    @Test
    @DisplayName("비로그인 401, limit 범위 밖 400, 남의 북마크는 보이지 않는다")
    void guards() throws Exception {
        long id = feed(author, "남의 북마크", "PUBLIC");
        jdbc.update("INSERT INTO feed_bookmarks (feed_id, user_id) VALUES (?, ?)", id, author);

        assertThat(contents(body(list().param("limit", "50")))).isEmpty();
        mvc.perform(get("/api/v1/me/bookmarked-feeds").servletPath("/api/v1").param("limit", "10"))
                .andExpect(status().isUnauthorized());
        mvc.perform(list().param("limit", "51")).andExpect(status().isBadRequest());
    }

    private MockHttpServletRequestBuilder list() {
        return get("/api/v1/me/bookmarked-feeds").servletPath("/api/v1").with(authentication(
                UsernamePasswordAuthenticationToken.authenticated(
                        new LoginUser(me), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static List<String> contents(String body) {
        return JsonPath.read(body, "$.feeds[*].content");
    }

    private long feed(long userId, String content, String visibility) {
        return jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, ?, ?) RETURNING id",
                Long.class, userId, content, visibility);
    }

    // 한 트랜잭션에서는 now()가 같아 북마크 시각을 직접 넣음 (넣는 순서가 뒤일수록 최신)
    private void bookmark(long feedId) {
        jdbc.update("INSERT INTO feed_bookmarks (feed_id, user_id, created_at) VALUES (?, ?, now() - make_interval(mins => ?))",
                feedId, me, minutesAgo--);
    }

    private long user() {
        String username = "b" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
