package com.pickong.moderation.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.feed.FeedTestIds;
import com.pickong.TestcontainersConfiguration;
import com.pickong.common.security.LoginUser;
import com.pickong.moderation.domain.vo.ReportTargetType;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** 회원 신고 HTTP가 서버 본문을 저장하는지 확인합니다. PostGIS 컨테이너가 필요합니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class ReportControllerIntegrationTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void deleteRows() {
        jdbc.update("DELETE FROM reports");
        jdbc.update("DELETE FROM feeds WHERE content LIKE 'report-api-%'");
        // 본문 없는 게시물(#362)은 content로 찾을 수 없어 테스트 회원의 게시물을 지움 (항목은 CASCADE)
        jdbc.update("DELETE FROM feeds WHERE user_id IN (SELECT id FROM users WHERE display_name = '접수API테스트')");
        // 증거 사진(#362) 기록은 신고 · 사진이 지워질 때 CASCADE. 테스트 회원의 사진을 지움
        jdbc.update("DELETE FROM media_files WHERE user_id IN (SELECT id FROM users WHERE display_name = '접수API테스트')");
        jdbc.update("DELETE FROM user_terms_agreements WHERE user_id IN (SELECT id FROM users WHERE display_name = '접수API테스트')");
        jdbc.update("DELETE FROM users WHERE display_name = '접수API테스트'");
    }

    @Test
    @DisplayName("접수는 201이고 스냅샷은 서버 본문이며 응답에는 원문이 없다")
    void createsAReportFromTheServerBody() throws Exception {
        long author = insertUser();
        long reporter = insertUser();
        agree(reporter);
        String original = "report-api-첫째 줄\n둘째 줄";
        long feed = insertFeed(author, original);

        var response = mvc.perform(api(post("/api/v1/reports"))
                        .with(authentication(member(reporter)))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetType":"POST","targetId":"%s","reason":"SPAM","detail":"광고",
                                 "text":"조작된 본문","reportedUserId":1}
                                """.formatted(FeedTestIds.publicId(jdbc, feed))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.targetType").value("POST"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.snapshot").doesNotExist())
                .andReturn();
        assertThat(response.getResponse().getContentAsString()).doesNotContain("조작된 본문").doesNotContain(original);

        long reportId = JSON.readTree(response.getResponse().getContentAsString()).get("id").asLong();
        JsonNode stored = JSON.readTree(jdbc.queryForObject(
                "SELECT snapshot FROM reports WHERE id = ?", String.class, reportId));
        assertThat(stored.get("text").asString()).isEqualTo(original);
        assertThat(stored.get("textScope").asString()).isEqualTo("FULL");
        assertThat(stored.get("textFormat").asString()).isEqualTo("FEED_ITEMS");
        assertThat(stored.get("reportedUserId").asLong()).isEqualTo(author);
        assertThat(jdbc.queryForObject("SELECT target_type FROM reports WHERE id = ?", String.class, reportId))
                .isEqualTo(ReportTargetType.FEED.name());
    }

    @Test
    @DisplayName("본문 없이 텍스트 항목만 쓴 게시물(#308)도 스냅샷 글이 비지 않는다 (#362)")
    void snapshotKeepsItemTextWithoutContent() throws Exception {
        long author = insertUser();
        long reporter = insertUser();
        agree(reporter);
        long feed = jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content, split_content) VALUES (?, NULL, TRUE) RETURNING id", Long.class, author);
        jdbc.update("INSERT INTO feed_notes (feed_id, sort_order, content) VALUES (?, 0, '항목에만 쓴 욕설')", feed);

        var response = mvc.perform(report(reporter, """
                        {"targetType":"POST","targetId":"%s","reason":"ABUSE"}
                        """.formatted(FeedTestIds.publicId(jdbc, feed))))
                .andExpect(status().isCreated())
                .andReturn();

        long reportId = JSON.readTree(response.getResponse().getContentAsString()).get("id").asLong();
        JsonNode stored = JSON.readTree(jdbc.queryForObject("SELECT snapshot FROM reports WHERE id = ?", String.class, reportId));
        assertThat(stored.get("text").asString()).isEqualTo("[텍스트 1] 항목에만 쓴 욕설");
        assertThat(stored.get("textFormat").asString()).isEqualTo("FEED_ITEMS");
    }

    @Test
    @DisplayName("게시물 신고는 그 순간 붙어 있던 사진을 report_media에 순서대로 기록하고, 게시물을 지워도 기록은 남는다 (#362)")
    void recordsEvidencePhotos() throws Exception {
        long author = insertUser();
        long reporter = insertUser();
        agree(reporter);
        long feed = insertFeed(author, "report-api-사진 글");
        long second = photo(author);
        long first = photo(author);
        jdbc.update("INSERT INTO feed_photos (feed_id, media_file_id, sort_order) VALUES (?, ?, 0), (?, ?, 1)", feed, first, feed, second);

        var response = mvc.perform(report(reporter, """
                        {"targetType":"POST","targetId":"%s","reason":"ABUSE"}
                        """.formatted(FeedTestIds.publicId(jdbc, feed))))
                .andExpect(status().isCreated())
                .andReturn();
        long reportId = JSON.readTree(response.getResponse().getContentAsString()).get("id").asLong();
        jdbc.update("DELETE FROM feeds WHERE id = ?", feed);

        assertThat(jdbc.queryForList(
                "SELECT media_file_id FROM report_media WHERE report_id = ? ORDER BY sort_order", Long.class, reportId))
                .containsExactly(first, second);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM media_files WHERE id IN (?, ?)", Long.class, first, second))
                .isEqualTo(2L);
    }

    @Test
    @DisplayName("없는 대상, 자기 글, 중복 신고, 기타 사유 누락은 각 오류로 거절한다")
    void rejectsInvalidReports() throws Exception {
        long author = insertUser();
        agree(author);
        long feed = insertFeed(author, "report-api-내 글");

        mvc.perform(report(author, "{\"targetType\":\"POST\",\"targetId\":\"" + java.util.UUID.randomUUID() + "\",\"reason\":\"SPAM\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("REPORT_TARGET_NOT_FOUND"));
        mvc.perform(report(author, "{\"targetType\":\"POST\",\"targetId\":\"" + FeedTestIds.publicId(jdbc, feed) + "\",\"reason\":\"ABUSE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("SELF_REPORT"));
        mvc.perform(report(author, "{\"targetType\":\"POST\",\"targetId\":\"" + FeedTestIds.publicId(jdbc, feed) + "\",\"reason\":\"ETC\",\"detail\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("REPORT_DETAIL_REQUIRED"));

        long reporter = insertUser();
        agree(reporter);
        long publicFeed = insertFeed(author, "report-api-공개");
        mvc.perform(report(reporter, "{\"targetType\":\"FEED\",\"targetId\":\"" + FeedTestIds.publicId(jdbc, publicFeed) + "\",\"reason\":\"SPAM\"}"))
                .andExpect(status().isCreated());
        mvc.perform(report(reporter, "{\"targetType\":\"POST\",\"targetId\":\"" + FeedTestIds.publicId(jdbc, publicFeed) + "\",\"reason\":\"COPYRIGHT\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_REPORT"));
        Integer count = jdbc.queryForObject("SELECT count(*) FROM reports WHERE target_id = ?", Integer.class, publicFeed);
        assertThat(count).isEqualTo(1);
    }

    private MockHttpServletRequestBuilder report(long reporterId, String json) {
        return api(post("/api/v1/reports"))
                .with(authentication(member(reporterId)))
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(json);
    }

    private void agree(long userId) {
        jdbc.update("""
                INSERT INTO user_terms_agreements (user_id, terms_id, agreed_at)
                SELECT ?, id, now() FROM terms WHERE is_required = TRUE
                """, userId);
    }

    private long insertUser() {
        String username = "s" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        return jdbc.queryForObject(
                "INSERT INTO users (username, display_name, email) VALUES (?, '접수API테스트', ?) RETURNING id",
                Long.class, username, username + "@example.com");
    }

    private long insertFeed(long userId, String content) {
        return jdbc.queryForObject(
                "INSERT INTO feeds (user_id, content) VALUES (?, ?) RETURNING id",
                Long.class, userId, content);
    }

    private long photo(long userId) {
        return jdbc.queryForObject(
                "INSERT INTO media_files (user_id, status, storage_key, purpose) VALUES (?, 'UPLOADED', ?, 'FEED') RETURNING id",
                Long.class, userId, "feeds/" + UUID.randomUUID() + ".webp");
    }

    private static MockHttpServletRequestBuilder api(MockHttpServletRequestBuilder builder) {
        return builder.servletPath("/api/v1");
    }

    private static UsernamePasswordAuthenticationToken member(long userId) {
        return UsernamePasswordAuthenticationToken.authenticated(
                new LoginUser(userId), null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
    }
}
