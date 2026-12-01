package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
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
 * 게시물 목록 cursor가 (작성 시각, 공개 id) 순서로 이어지는지 실제 DB로 확인함 (#200)
 * 프로필 목록(GET /users/{username}/feeds)으로 확인함. 추천 · 팔로잉 탭도 같은 cursor와 같은 묶음 비교를 씀
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class FeedCursorPagingIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long me;
    private String myName;

    @BeforeEach
    void setUp() {
        myName = "c" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        me = jdbc.queryForObject("INSERT INTO users (username, email) VALUES (?, ?) RETURNING id",
                Long.class, myName, myName + "@example.com");
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, me);
    }

    @Test
    @DisplayName("작성 시각이 최신인 글부터, limit 1로 끝까지 따라가면 빠짐 · 중복 없이 모두 나옴")
    void newestFirstWithoutGapsOrDuplicates() throws Exception {
        insertFeed("첫째", "2026-11-01T00:00:00Z");
        insertFeed("셋째", "2026-11-03T00:00:00Z");
        insertFeed("둘째", "2026-11-02T00:00:00Z");

        assertThat(allPages()).containsExactly("셋째", "둘째", "첫째");
    }

    @Test
    @DisplayName("작성 시각이 같은 글도 공개 id 순서로 이어져 페이지 사이에서 빠지거나 겹치지 않음")
    void sameCreatedAtUsesPublicIdOrder() throws Exception {
        for (int i = 0; i < 5; i++) {
            insertFeed("같은 시각 " + i, "2026-11-05T12:00:00Z");
        }

        List<String> pages = allPages();

        assertThat(pages).hasSize(5).doesNotHaveDuplicates();
        List<String> byPublicIdDesc = jdbc.queryForList(
                "SELECT content FROM feeds WHERE user_id = ? ORDER BY public_id DESC", String.class, me);
        assertThat(pages).isEqualTo(byPublicIdDesc);
    }

    @Test
    @DisplayName("nextCursor는 숫자 id를 담지 않은 문자열 (풀어 봐도 작성 시각 + 공개 id뿐)")
    void cursorHidesInternalId() throws Exception {
        long older = insertFeed("오래된 글", "2026-11-01T00:00:00Z");
        insertFeed("새 글", "2026-11-02T00:00:00Z");

        String body = body(get("/api/v1/users/" + myName + "/feeds").param("limit", "1"));
        String cursor = JsonPath.read(body, "$.nextCursor");

        assertThat(cursor).matches("[A-Za-z0-9_-]+");
        String decoded = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
        // 풀면 정확히 "작성 시각(마이크로초)_공개 id" 두 값뿐 (숫자 id가 들어갈 자리가 없음)
        // 숫자 id가 문자열에 '없다'로 확인하면 시각 · UUID에 같은 숫자가 우연히 있을 때 실패해서 이렇게 확인함
        String expected = jdbc.queryForObject(
                "SELECT (EXTRACT(EPOCH FROM created_at) * 1000000)::bigint || '_' || public_id::text"
                        + " FROM feeds WHERE content = '새 글' AND user_id = ?",
                String.class, me);
        assertThat(decoded).isEqualTo(expected);
        assertThat(older).isPositive();
    }

    @Test
    @DisplayName("예전 숫자 cursor나 망가진 cursor는 400 INVALID_CURSOR (세 목록 모두)")
    void invalidCursorIs400() throws Exception {
        mvc.perform(as(get("/api/v1/users/" + myName + "/feeds").param("limit", "1").param("cursor", "1480")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
        for (String tab : List.of("recommended", "following")) {
            mvc.perform(as(get("/api/v1/feeds").param("tab", tab).param("limit", "1").param("cursor", "%%%")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_CURSOR"));
        }
    }

    @Test
    @DisplayName("다음 페이지를 받기 전에 cursor의 글이 지워져도 그다음 글부터 이어짐")
    void deletedCursorFeedStillContinues() throws Exception {
        insertFeed("첫째", "2026-11-01T00:00:00Z");
        insertFeed("둘째", "2026-11-02T00:00:00Z");
        insertFeed("셋째", "2026-11-03T00:00:00Z");
        String body = body(get("/api/v1/users/" + myName + "/feeds").param("limit", "1"));
        String cursor = JsonPath.read(body, "$.nextCursor");

        jdbc.update("DELETE FROM feeds WHERE user_id = ? AND content = '셋째'", me);
        String next = body(get("/api/v1/users/" + myName + "/feeds").param("limit", "1").param("cursor", cursor));

        assertThat(JsonPath.<List<String>>read(next, "$.feeds[*].content")).containsExactly("둘째");
    }

    // limit=1로 nextCursor를 따라가며 마지막 페이지까지 모음
    private List<String> allPages() throws Exception {
        List<String> collected = new ArrayList<>();
        String cursor = null;
        for (int page = 0; page < 50; page++) {
            MockHttpServletRequestBuilder request = get("/api/v1/users/" + myName + "/feeds").param("limit", "1");
            if (cursor != null) {
                request.param("cursor", cursor);
            }
            String body = body(request);
            collected.addAll(JsonPath.<List<String>>read(body, "$.feeds[*].content"));
            if (!Boolean.TRUE.equals(JsonPath.read(body, "$.hasNext"))) {
                return collected;
            }
            cursor = JsonPath.read(body, "$.nextCursor");
        }
        throw new AssertionError("페이지가 끝나지 않음");
    }

    private String body(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(as(request)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(me), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }

    private long insertFeed(String content, String createdAt) {
        return jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, visibility, created_at) VALUES (?, ?, 'PUBLIC', CAST(? AS timestamptz)) RETURNING id",
                Long.class, me, content, createdAt);
    }
}
