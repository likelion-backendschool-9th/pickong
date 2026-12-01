package com.pickong.feed.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.feed.FeedTestIds;
import com.jayway.jsonpath.JsonPath;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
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

/** 최상위 댓글 정렬(sort=oldest 기본 · newest)과 커서로 다음 페이지를 이어 받는지 실제 DB로 확인함 (#225) */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class CommentSortIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    private long viewer;
    private long feed;
    /** 단 순서대로 (id 오름차순) */
    private final List<String> written = new ArrayList<>();

    @BeforeEach
    void setUp() {
        viewer = insertUser();
        feed = jdbc.queryForObject("INSERT INTO feeds (user_id, content, visibility) VALUES (?, '본문', 'PUBLIC') RETURNING id",
                Long.class, viewer);
        for (int i = 1; i <= 5; i++) {
            long id = jdbc.queryForObject("INSERT INTO comments (feed_id, user_id, content) VALUES (?, ?, ?) RETURNING id",
                    Long.class, feed, viewer, "댓글" + i);
            written.add(String.valueOf(id));
        }
        // 답글은 최상위 목록에 나오지 않고 정렬과도 상관없어야 됨
        jdbc.update("INSERT INTO comments (feed_id, user_id, content, parent_id) VALUES (?, ?, '답글', ?)",
                feed, viewer, Long.valueOf(written.get(0)));
    }

    @Test
    @DisplayName("sort를 안 주면 오래된순, 2개씩 커서로 이어 받아도 순서가 이어짐")
    void oldestByDefaultAcrossPages() throws Exception {
        assertThat(allPages(null)).containsExactlyElementsOf(written);
        assertThat(allPages("oldest")).containsExactlyElementsOf(written);
    }

    @Test
    @DisplayName("sort=newest면 최신순, 2개씩 이어 받아도 순서가 이어짐")
    void newestAcrossPages() throws Exception {
        List<String> reversed = new ArrayList<>(written);
        java.util.Collections.reverse(reversed);

        assertThat(allPages("newest")).containsExactlyElementsOf(reversed);
    }

    @Test
    @DisplayName("허용되지 않은 sort는 400 INVALID_COMMENT_SORT")
    void invalidSort() throws Exception {
        mvc.perform(as(get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments").param("limit", "2").param("sort", "popular")))
                .andExpect(status().isBadRequest())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code").value("INVALID_COMMENT_SORT"));
    }

    // limit=2로 nextCursor를 따라 마지막 페이지까지 최상위 댓글 id를 모음
    private List<String> allPages(String sort) throws Exception {
        List<String> ids = new ArrayList<>();
        Object cursor = null;
        for (int page = 0; page < 10; page++) {
            MockHttpServletRequestBuilder request = get("/api/v1/feeds/" + FeedTestIds.publicId(jdbc, feed) + "/comments").param("limit", "2");
            if (sort != null) request.param("sort", sort);
            if (cursor != null) request.param("cursor", cursor.toString());
            String body = mvc.perform(as(request)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            List<String> pageIds = JsonPath.read(body, "$.comments[*].id");
            ids.addAll(pageIds);
            List<String> parents = JsonPath.read(body, "$.comments[*].parentId");
            assertThat(parents).allMatch(java.util.Objects::isNull);
            if (!Boolean.TRUE.equals(JsonPath.read(body, "$.hasNext"))) {
                return ids;
            }
            cursor = JsonPath.read(body, "$.nextCursor");
        }
        throw new AssertionError("페이지가 끝나지 않음");
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder request) {
        return request.servletPath("/api/v1").with(csrf()).with(authentication(UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(viewer), null, List.of(new SimpleGrantedAuthority("ROLE_USER")))));
    }

    private long insertUser() {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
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
