package com.pickong.user.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.pickong.TestcontainersConfiguration;
import com.pickong.auth.adapter.in.security.AuthCookies;
import com.pickong.auth.application.port.in.TokenUseCase;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** GET · PUT /me/default-visibility 기본 공개 범위 통합 테스트 (#482). 실제 PostgreSQL · 보안 필터 · 쿠키를 그대로 거칩니다. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class DefaultVisibilityIntegrationTest {

    private static final String PATH = "/api/v1/me/default-visibility";
    private static final String CHANGED = "{\"post\":\"FOLLOWERS\",\"collection\":\"PUBLIC\"}";

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TokenUseCase tokenUseCase;

    private long me;
    private Cookie access;

    @BeforeEach
    void setUp() {
        jdbc.update("DELETE FROM user_terms_agreements");
        jdbc.update("DELETE FROM user_social_accounts");
        jdbc.update("DELETE FROM refresh_tokens");
        jdbc.update("DELETE FROM users"); // user_settings는 ON DELETE CASCADE로 같이 지워짐
        me = jdbc.queryForObject("INSERT INTO users (username) VALUES ('visuser') RETURNING id", Long.class);
        access = new Cookie(AuthCookies.ACCESS_TOKEN, tokenUseCase.issue(me).accessToken());
    }

    private ResultActions getVisibility() throws Exception {
        return mvc.perform(get(PATH).servletPath("/api/v1").cookie(access));
    }

    private ResultActions putVisibility(String json) throws Exception {
        return mvc.perform(put(PATH).servletPath("/api/v1").with(csrf()).cookie(access)
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private int rows() {
        return jdbc.queryForObject("SELECT count(*) FROM user_settings WHERE user_id = ?", Integer.class, me);
    }

    @Test
    @DisplayName("GET: 저장한 적이 없으면 게시물 = PUBLIC, 컬렉션 = PRIVATE이고 행을 만들지 않는다")
    void defaults() throws Exception {
        getVisibility()
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.post").value("PUBLIC"))
                .andExpect(jsonPath("$.collection").value("PRIVATE"));

        assertThat(rows()).isZero();
    }

    @Test
    @DisplayName("GET · PUT: 로그인하지 않으면 401")
    void requiresLogin() throws Exception {
        mvc.perform(get(PATH).servletPath("/api/v1")).andExpect(status().isUnauthorized());
        mvc.perform(put(PATH).servletPath("/api/v1").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(CHANGED))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("PUT: 처음 저장하면 행을 만들고 저장한 값을 돌려주며, 다시 읽어도 같다")
    void save() throws Exception {
        putVisibility(CHANGED)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.post").value("FOLLOWERS"))
                .andExpect(jsonPath("$.collection").value("PUBLIC"));

        getVisibility()
                .andExpect(jsonPath("$.post").value("FOLLOWERS"))
                .andExpect(jsonPath("$.collection").value("PUBLIC"));
        Map<String, Object> row = jdbc.queryForMap(
                "SELECT default_feed_visibility, default_collection_visibility FROM user_settings WHERE user_id = ?", me);
        assertThat(row).containsEntry("default_feed_visibility", "FOLLOWERS")
                .containsEntry("default_collection_visibility", "PUBLIC");
    }

    @Test
    @DisplayName("PUT: 다른 설정(알림 · 지도)은 덮어쓰지 않고, 다른 설정을 바꿔도 기본 공개 범위는 그대로")
    void keepsOtherSettings() throws Exception {
        mvc.perform(patch("/api/v1/me/map-settings").servletPath("/api/v1").with(csrf()).cookie(access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mapScope\":\"MINE_ONLY\"}"))
                .andExpect(status().isOk());

        putVisibility(CHANGED).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("SELECT map_scope FROM user_settings WHERE user_id = ?", String.class, me))
                .isEqualTo("MINE_ONLY");

        mvc.perform(patch("/api/v1/me/map-settings").servletPath("/api/v1").with(csrf()).cookie(access)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mapScope\":\"ALL\"}"))
                .andExpect(status().isOk());
        getVisibility()
                .andExpect(jsonPath("$.post").value("FOLLOWERS"))
                .andExpect(jsonPath("$.collection").value("PUBLIC"));
    }

    @Test
    @DisplayName("PUT: 값이 빠지거나 세 값이 아니면(소문자 · 숫자 · null · 모르는 값) 400 INVALID_INPUT이고 저장하지 않는다")
    void invalid() throws Exception {
        for (String body : List.of(
                "{\"post\":\"PUBLIC\"}",
                "{\"collection\":\"PUBLIC\"}",
                "{\"post\":\"public\",\"collection\":\"PRIVATE\"}",
                "{\"post\":\"PUBLIC\",\"collection\":1}",
                "{\"post\":null,\"collection\":\"PRIVATE\"}",
                "{\"post\":\"FRIENDS\",\"collection\":\"PRIVATE\"}")) {
            putVisibility(body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_INPUT"));
        }
        assertThat(rows()).isZero();
    }
}
